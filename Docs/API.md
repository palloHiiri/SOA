# API and security

## Client Service

Base path in the WAR deployment is `/client-service-v1.0.0`; standalone mode has no context prefix. Protected endpoints require the realm role `rb:clientsSrv:baseUse`. The subject is taken from the validated JWT `sub` claim.

- `POST /api/v1/clients/me` — create or retrieve the current user's profile.
- `GET /api/v1/clients/me` — get the current user's profile.
- `PATCH /api/v1/clients/me` — update supported profile fields.
- `GET /api/v1/document-types` — list document types.
- `GET /api/v1/benefit-types` — list benefit types.
- `GET /api/v1/clients/me/passengers` — list the current client's passengers.
- `POST /api/v1/clients/me/passengers` — create a passenger together with their document.
- `GET /api/v1/clients/me/passengers/{passengerId}` — get one owned passenger.
- `PATCH /api/v1/clients/me/passengers/{passengerId}` — update passenger fields.
- `DELETE /api/v1/clients/me/passengers/{passengerId}` — delete an owned passenger.
- `GET /api/v1/clients/me/passengers/{passengerId}/document` / `PUT .../document` — read or replace the passenger document.
- `GET /api/v1/clients/me/cart` — get the current client's cart.
- `POST /api/v1/clients/me/cart/items` — add a ticket/passenger pair after server-side availability validation.
- `DELETE /api/v1/clients/me/cart/items/{cartItemId}` — remove an owned cart item.

Document types include the `schema` property (JSON Schema Draft 2020-12). The frontend uses this schema to render the document form; the server remains authoritative and validates `documentData` on write. `benefitId` references an active benefit type.

## Ticket Service and Mule REST adapter

The public REST contract remains unchanged, but it is now implemented by Mule ESB rather than by the Tickets application. APISIX routes `/api/v1/tickets*` to Consul service `tickets-service`, which is the Mule REST adapter. Mule forwards each operation to the SOAP 1.1 endpoint of `tickets-soap-service`. The Tickets WAR is deployed in Tomcat under `/ticket-service-v1.0.0` and exposes `/ws/tickets`; its WSDL is available at `/ticket-service-v1.0.0/ws/tickets.wsdl`.

The adapter preserves these REST operations:

- `GET /api/v1/tickets/ticket-types` — public list of ticket types.
- `GET /api/v1/tickets/{ticketId}` — get a ticket by UUID.
- `GET /api/v1/tickets?tripId={tripId}&carriageId={carriageId}` — list tickets for a carriage on a trip.
- `GET /api/v1/tickets?tripId={tripId}&carriageId={carriageId}&carriageSeatId={carriageSeatId}` — get one ticket for a seat.
- `POST /api/v1/tickets/bulk` — return pricing data for up to 100 ticket UUIDs; body: `{"ticketIds":["UUID"]}`.
- `POST /api/v1/tickets/batch-check` — return existing ticket UUIDs from a list of up to 200 IDs; body: `{"ticketIds":["UUID"]}`.
- `GET /api/v1/tickets/search?originId={id}&destinationId={id}&date={yyyy-MM-dd}` — find direct trips and their published tickets.
- `POST /api/v1/tickets/trips/{id}/publish` — publish tickets for a trip.

Protected read, lookup and search operations require `rb:ticketsSrv:baseUse`; publishing requires `rb:ticketsSrv:admin`. The ticket-type dictionary remains public. Mule does not own ticket data or implement business rules: it only maps the existing REST requests/responses to/from SOAP messages. Booking, Rating and Orders continue to call the same REST URLs through Consul service ID `tickets-service`; they do not depend on Mule-specific APIs or SOAP.

## Authentication and errors

Browser login/logout uses Keycloak Authorization Code + PKCE through APISIX `/auth/*` routes. Protected API routes use `unauth_action: deny`: unauthenticated browser API calls receive `401` rather than an OIDC redirect from `fetch`; the SPA starts login through a top-level navigation to `/auth/login`. Public reference-data routes remain public. Backend services independently validate access tokens as OAuth2 Resource Servers and map realm roles to Spring authorities; the SPA does not check roles. The local `railbooking-cli` client remains available for development API testing.

- `400` — malformed request or validation failure.
- `401` — missing or invalid token on protected endpoints.
- `403` — token lacks the required role.
- `404` — requested single resource does not exist.
- `503` — required downstream service is unavailable.


## Request validation and database errors

Request DTOs are validated before business logic. Passenger names accept Unicode letters and common separators, phone values are format-checked, dates of birth cannot be in the future, and numeric identifiers must be positive. Document payloads are checked against the JSON Schema belonging to the selected document type.

Validation failures return `400` with a `message` and an `errors` array containing field names and validation messages. Malformed JSON and invalid path/query parameters return a generic `400`. Database integrity conflicts return a generic `409`; internal database constraint names and SQL messages are never included in API responses.

Current backend services execute database reads and writes in serializable transactions with up to three total attempts for PostgreSQL serialization failures and deadlocks. See [Transactions, DTOs and request validation](TRANSACTIONS-VALIDATION.md) for the retry policy and implementation details.

## Booking Service

Base path in the WAR deployment is `/booking-service-v1.0.0`; standalone mode has no context prefix. Availability checks require `rb:bookingSrv:baseUse`; dictionaries are public.

- `GET /api/v1/bookings/states` — public booking state dictionary (`FREE`, `LOCKED`, `BOOKED`).
- `GET /api/v1/bookings/change-reasons` — public history reason dictionary.
- `POST /api/v1/bookings/availability-checks` — check one ticket; body: `{"ticketId":"UUID"}`.
- `POST /api/v1/bookings/availability-checks/batch` — check up to 200 unique ticket UUIDs; body: `{"ticketIds":["UUID"]}`.
- `GET /api/v1/bookings/availability-checks?tripId={tripId}&carriageId={carriageId}` — check all tickets in a carriage for a trip.

Availability response items contain `ticketId`, `exists`, `bookingState` and `available`. A ticket without a local booking row is treated as `FREE`; availability reads do not create booking rows. A missing ticket is returned with `exists=false`, `bookingState=null`, `available=false`. If Tickets Service cannot be reached, the endpoint returns `503`; it never treats an unavailable downstream service as an available ticket. Availability is a snapshot and does not guarantee that a later booking will succeed.

## Booking events

Booking, confirmation and refund commands are consumed asynchronously from JetStream. Orders publishes these subjects:

- `railway.orders.booking.requested` (`BookingRequested`) — acquire temporary locks.
- `railway.orders.booking.confirmed` (`BookingConfirmed`) — confirm after payment.
- `railway.orders.refund.requested` (`RefundRequested`) — legacy release of booked tickets after financial refund.
- `railway.orders.booking.cancel.requested` (`BookingCancelled`) — idempotent compensation for both locked and confirmed tickets.

Booking publishes results to `railway.booking.orders.booking.completed`, `railway.booking.orders.booking.confirmation.completed`, `railway.booking.orders.refund.completed`, and `railway.booking.orders.booking.cancellation.completed`. Booking responds with `BookingCompleted`, `BookingConfirmationCompleted` and `RefundCompleted`. Every event uses the common envelope (`eventId`, `eventType`, `schemaVersion`, `occurredAt`, `correlationId`, `causationId`, `payload`). The payload contains `orderId` and `ticketIds`; responses additionally contain `success` and `reason`. When the request originated from Conductor, the result envelope additionally contains `workflowId` and `taskRefName` so an event handler can complete the exact waiting workflow task.

Booking is atomic for the full ticket list. A reservation first moves all tickets from `FREE` to `LOCKED`; after payment confirmation all move to `BOOKED`. Refund requests release all tickets only when all belong to the specified order and are `BOOKED`. The reservation lock defaults to 30 minutes. Inbox/Outbox and booking history provide message and business idempotency; JetStream delivery is at-least-once.


## Orders Service

Base path in the WAR deployment is `/orders-service-v1.0.0`; protected public endpoints require `rb:ordersSrv:baseUse`.

- `POST /api/v1/orders` — create an order from 1–100 cart item IDs; requires `Idempotency-Key`.
- `GET /api/v1/orders?page=0&size=20` — get a paginated list of orders belonging only to the authenticated JWT subject; `size` is limited to 1–100.
- `GET /api/v1/orders/{orderId}` — get an order owned by the authenticated client. The response includes `paymentSessionId` when the asynchronous booking step has created it, plus safe ticket summaries (`ticketId`, `tripId`, `carriageId`, `carriageSeatId`, ticket type and price) without passenger or document snapshots.

The synchronous checkout snapshots Clients, Tickets and Rating data and checks availability with Booking. The Orders Outbox then starts the Conductor `ticket_purchase` workflow. Internal `/internal/api/v1/orders/**` endpoints are not routed through APISIX and require `X-Conductor-Internal-Key`.

See [Orders & Payments — business flow, database and integration contracts](ORDERS-PAYMENTS.md) for the Purchase Saga, compensation sequence, fulfillment workflow and database model.


## Clients internal checkout API

- `GET /internal/api/v1/clients/me/checkout-context?cartItemIds=...` — token-relay, returns selected cart items and immutable passenger/document checkout context.
- `POST /internal/api/v1/clients/{clientId}/cart/clear-for-order` — requires `rb:clientsSrv:internalUse`, idempotent by client/order/operation.
- `POST /internal/api/v1/clients/{clientId}/cart/restore-for-order` — requires `rb:clientsSrv:internalUse`, restores exact cart snapshots and does not re-check availability.

## Payments API (local simulator)

- `GET /api/v1/payments/sessions/{paymentSessionId}` — session details for the authenticated owner.
- `POST /api/v1/payments/sessions/{paymentSessionId}/attempts` — simulated `SUCCESS`/`FAILURE`, requires `Idempotency-Key`; enabled only in local Compose.
