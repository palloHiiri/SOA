# Database model

Each service owns its database. Liquibase manages schemas; applications use `ddl-auto: validate` and do not run schema migrations at startup.

## Client Service — `clientsdb`

- `clients`: local profile keyed by Keycloak `sub` (`keycloak_subject`), optional phone, timestamps.
- `passengers`: passenger identity data, owner client, optional benefit FK.
- `document_types`: immutable reference data with JSON Schema.
- `passenger_document`: one row per passenger, JSONB document data, FK to document type.
- `benefit_types`: benefit reference data.
- `client_cart`: cart items identified by UUID; `ticket_id` is external and has no FK.
- `cart_operations`: idempotency ledger for `CLEAR_FOR_ORDER` and `RESTORE_FOR_ORDER`, including the exact request and result snapshots.

## Ticket Service — `ticketsdb`

- `ticket_types`: local dictionary of service classes, such as economy and business.
- `tickets`: `ticket_id` UUID, `trip_id` BIGINT, `carriage_id` BIGINT, `carriage_seat_id` INTEGER, `ticket_type_id` FK and `created_at`. `UNIQUE (trip_id, carriage_id, carriage_seat_id)` prevents duplicate tickets for the same seat on a trip.

There is no `updated_at`: ticket updates are not part of the current API. Passenger age categories and benefits are not ticket service classes and will be handled during purchase. IDs owned by Railway Catalog and Scheduling are stored as scalar references; no cross-service foreign keys are created.

## Test data

Development seed migrations live separately under `Database/Test-Data/<service-name>/`. The Keycloak test account has the fixed subject `8b8b0e6e-0a25-4e66-a2e8-2c5f7c3b9a10`; the Client Service test-data migration inserts the corresponding `clients` row. This avoids a runtime patcher or querying Keycloak from a database migration.


## Booking Service (`bookingdb`)

- `booking_states` — `FREE`, `LOCKED`, `BOOKED` reference values.
- `change_reasons` — booking request, payment confirmation, refund, cancellation and lock timeout reasons.
- `bookings` — one row per ticket, unique `ticket_id`, denormalized `last_status_id` and optional `lock_expires_at`. Rows are created only when a booking command is received.
- `booking_histories` — immutable state changes, including the originating Orders `booking_order_id`. A partial unique index prevents duplicate action history for the same order, booking and reason.
- `booking_order_cancellations` — durable order tombstones that reject late booking/confirmation commands and prevent reacquisition after cancellation.
- `message_processing_states` — common processing states used by Inbox and Outbox.
- `inbox_messages` — persisted inbound events, delivery deduplication by unique `event_id`, retry/lease metadata and processing outcome.
- `outbox_messages` — outbound events committed in the same transaction as the booking transition, with publish retry metadata.

`bookingdb` is migrated independently by Liquibase. Booking Service uses Hibernate schema validation and its own runtime DB role.


## Orders Service (`ordersdb`)

The Orders schema is introduced by `Database/orders`. It contains `orders` with a JSONB client-profile snapshot and fulfillment metadata, immutable passenger/document snapshots, per-item ticket/pricing snapshots, and the original checkout cart-item set with stable request/removal positions. Its Outbox starts Conductor; an Inbox table is reserved for future inbound integration. See [Orders & Payments contracts](ORDERS-PAYMENTS.md) for column semantics, lifecycle rules and compensation behavior.

## Payments Service (`paymentsdb`)

The Payments schema is introduced by `Database/payments`. It separates payment sessions, payment attempts and refund attempts, with local Inbox/Outbox tables and a per-order control/tombstone table that serializes session creation against cancellation. One session belongs to one order; multiple attempts can be recorded in that session. Session rows store the owning Keycloak subject and Conductor workflow/task references so only the owner can use the simulator and asynchronous success/expiry events can complete the payment-wait task. Payments is the source of truth for captured and refunded funds. See [Orders & Payments contracts](ORDERS-PAYMENTS.md).
