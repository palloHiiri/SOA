# Orders & Payments — business flow, database and integration contracts

## 1. Service boundaries

- **Orders** owns orders, checkout-time snapshots, the order lifecycle and the decision to start or compensate purchase/fulfillment processing.
- **Payments** owns payment sessions, attempts and refunds. It is the source of truth for captured and returned money.
- **Booking** owns temporary ticket locks and confirmed reservations.
- **Clients** owns the live cart and passenger master data. Orders stores a point-in-time copy. The destination email is read from the signed Keycloak access-token `email` claim and stored as `orders.notification_email`; `email_verified` is deliberately not required.
- **Conductor** orchestrates distributed steps and compensations. It does not own business state.
- **NATS JetStream** transports commands and events. Booking and Payments persist inbound commands in Inbox and outgoing results in Outbox.

Each backend service owns a separate PostgreSQL database. There are no cross-database foreign keys.

## 2. Implemented checkout API

`POST /api/v1/orders` requires `rb:ordersSrv:baseUse`, an `Idempotency-Key` header (1–128 characters), and 1–100 unique `cartItemIds`.

Orders performs the synchronous checkout work before returning:

1. Reads the selected cart items and passenger/document context from Clients using the authenticated user's JWT.
2. Rejects duplicate ticket IDs so one seat cannot be assigned to multiple passengers in one order.
3. Obtains ticket metadata from Tickets.
4. Calculates prices and the default currency through Rating. Client-supplied prices are never trusted.
5. Checks all ticket IDs with Booking. This is a pre-check only; the asynchronous lock remains authoritative.
6. Requires a syntactically valid email claim from Keycloak (without checking `email_verified`). In one serializable Orders transaction, stores the order, email, passenger/document snapshots, ticket/pricing snapshots, cart item snapshots and the workflow-start Outbox row.
7. Returns the order in `CREATED` state. The Conductor workflow is launched asynchronously by the Orders Outbox publisher.

The idempotency key is scoped to the authenticated Keycloak subject. Orders stores a SHA-256 hash of the cart item ID list: repeating the same key and payload returns the existing order; reusing the key with a different payload returns `409`.

`GET /api/v1/orders/{orderId}` returns an order only to its owner. Public API responses do not expose passenger/document snapshots.

## 3. Purchase Saga — `ticket_purchase`

The registered Conductor workflow performs these steps:

| Step | Action | Compensation |
|---|---|---|
| 1 | Orders: `CREATED -> IN_PROGRESS` | Orders: `CANCELLING -> FAILED` after compensation |
| 2 | Clients: remove only the selected cart items | Restore only items confirmed as removed by this order |
| 3 | Booking: lock all tickets for `orderId` | Cancel this order's locks or confirmed reservations |
| 4 | Payments: create one session and wait for payment | Close the session; refund if a capture already succeeded |
| 5 | Booking: confirm the reservation after payment success | Booking cancellation handles both `LOCKED` and `BOOKED` after payment compensation |
| 6 | Orders: `IN_PROGRESS -> BOOKING_SUCCESS` | Purchase commit point; transient failures retry and do not roll back the sale |

The workflow uses NATS JetStream event tasks for Booking and Payments. Event envelopes carry stable per-command IDs, `workflowInstanceId`, `correlationId`, and `taskRefName`. Booking/Payments result handlers complete the exact Conductor task using the returned workflow ID and task reference.

On a definitive business failure, payment-session expiry, or exhausted critical task retries, Conductor starts `ticket_purchase_compensation`. Compensation runs in reverse dependency order:

1. Orders transitions to `CANCELLING`.
2. Payments cancellation completes only after new payments are blocked and any captured money has been refunded.
3. Booking cancellation releases this order's `LOCKED` or `BOOKED` tickets.
4. Clients restores only cart items that Orders recorded as removed by checkout.
5. Orders transitions to `FAILED`.

Compensation tasks use long-lived retries. A temporary dependency outage must not be treated as proof that compensation is complete. Payment cancellation and Booking cancellation are idempotent. Payments also creates an order-control tombstone under a row lock: if cancellation wins the race against a delayed session-create command, that later command is rejected and cannot reopen payment for the cancelled order.

The payment session lasts 20 minutes. Multiple failed attempts do not close an open session. `PaymentSucceeded` means a successful payment transaction has been recorded. A late capture after cancellation is handled inside Payments and refunded; it must not restart the purchase workflow.

## 4. Order states

`orders.status`:

- `CREATED` — checkout snapshots and workflow-start Outbox row committed.
- `IN_PROGRESS` — Purchase Saga started.
- `CANCELLING` — Purchase Saga compensation is in progress.
- `BOOKING_SUCCESS` — payment succeeded and Booking confirmed the tickets; purchase commit point.
- `FAILED` — Purchase Saga failed and compensations completed, or workflow launch was conclusively unrecoverable.
- `SUCCESS` — ticket fulfillment completed.

`orders.fulfillment_status`:

- `PENDING` — waiting for fulfillment.
- `GENERATING` — Template Engine is generating ticket documents.
- `GENERATED` — document IDs are stored in Orders.
- `DELIVERING` — Notification is delivering the documents.
- `COMPLETED` — delivery acknowledged.
- `FAILED` — fulfillment attempt failed; the sale remains successful and can be retried.

`BOOKING_SUCCESS` is the commit point. A Template Engine or Notification failure never releases tickets and never triggers a refund.

## 5. Fulfillment workflow — `ticket_fulfillment`

The workflow definition is registered in Conductor. Orders starts it automatically through a second Outbox row when the purchase Saga reaches `BOOKING_SUCCESS`. The fulfillment workflow ID is stored separately from the purchase workflow ID.

The workflow:

1. Load immutable client, ticket, pricing, passenger and document snapshots from Orders.
2. Send them to Template Engine through `railway.orders.fulfillment.requested` and wait for `TemplateFulfillmentCompleted`.
3. Store generated document IDs and move fulfillment to `GENERATED`, then `DELIVERING`.
4. Send the document IDs to Notification through `railway.orders.notification.delivery.requested` and wait for `NotificationDeliveryCompleted`.
5. Mark the order `SUCCESS` only after delivery is acknowledged.

`ticket_fulfillment_failure` marks fulfillment `FAILED` without changing `orders.status` from `BOOKING_SUCCESS`.

## 6. Orders database — `ordersdb`

- `orders` stores client ownership and a JSONB snapshot of Clients-owned profile fields, lifecycle, total/currency, idempotency hash, Conductor workflow IDs, payment session ID, failure metadata and fulfillment metadata.
- `order_items` stores one row per ticket/passenger pair and the agreed price.
- `order_item_snapshots` stores immutable Tickets and Rating responses as JSONB.
- `order_passenger_snapshots` stores passenger and document data as separate JSONB objects.
- `order_cart_items` stores original cart IDs, ticket/passenger references and the exact set removed by checkout. Its own row ID is separate from the original cart item ID so a restored cart item can safely participate in a later order.
- `inbox_messages` and `outbox_messages` provide message idempotency and retry state. Orders currently uses Outbox to launch Conductor; Booking and Payments own their NATS Inbox/Outbox processing.

Personal passenger/document snapshots must not be written to application logs. They are available only through internal fulfillment endpoints protected by `X-Conductor-Internal-Key`.

## 7. Conductor and internal API security

Conductor is reachable only on loopback-published host ports and the private Docker network. The Orders internal endpoints are not routed through APISIX. Every `/internal/api/v1/orders/**` request requires `X-Conductor-Internal-Key`; comparison uses a constant-time byte comparison. The key is injected from `.env` into the bootstrap process and the registered HTTP task definitions. It must never be logged or committed to source control.

Before starting `ticket_purchase`, the Orders Outbox publisher queries Conductor by the unique order correlation ID. If a prior start succeeded but its HTTP response was lost, the publisher reuses that workflow ID instead of starting a duplicate. The actual Conductor workflow ID is persisted in Orders.

Orders marks an order `FAILED` after the 10-minute `CREATED` recovery threshold only when workflow start has become permanently unrecoverable (Outbox exhausted its retries). A successful Conductor submission is not treated as a business completion; the workflow must advance the order itself.
