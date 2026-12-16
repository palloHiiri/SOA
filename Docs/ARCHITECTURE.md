# Architecture

## Components

- **APISIX** is the external API gateway. Its configuration store is **etcd**; Redis supports gateway sessions and rate limiting.
- **Keycloak** is the identity provider. It issues OIDC access tokens; each backend validates JWT signatures and issuer independently.
- **Consul** provides service registration and discovery. Tomcat WAR applications publish their `contextPath`; Mule registers the compatibility REST adapter as `tickets-service`, while the SOAP Tickets WAR registers separately as `tickets-soap-service`.
- **PostgreSQL** hosts separate `clientsdb`, `ticketsdb`, `ratingdb`, `bookingdb`, `ordersdb`, `paymentsdb`, `conductordb` and `keycloak` databases.
- **NATS JetStream** transports booking, confirmation, cancellation, payment and fulfillment commands/events. A one-shot NATS CLI provisioner imports the stream and durable pull consumers from JSON configuration files; NUI is provided for local inspection and management.
- **Liquibase** is an infrastructure migration job. It applies schema migrations and separate development test-data changelogs; applications use Hibernate validation only.
- **Backend/Common** is a shared Maven module containing reusable Spring configuration, Consul registration, service URL resolution and serializable transaction execution. All current backend services depend on this module.
- **Tomcat 10.1** hosts the backend WAR applications, including `ticket-service-v1.0.0.war`, which exposes SOAP 1.1 only. **Mule Kernel 4.9.0 Community** hosts the REST compatibility adapter. REST routing and JSON ↔ SOAP/XML mapping are implemented declaratively in Mule XML/DataWeave; a small Java module helper is used only for Consul service discovery.

## Startup dependency graph

```mermaid
flowchart TD
  A[Consul] --> G[APISIX]
  B[etcd] --> G
  C[Redis] --> G
  D[PostgreSQL] --> E[Liquibase: service schemas + test data]
  N[NATS JetStream] --> P[NATS provisioner]
  P --> K[Conductor: Purchase/Fulfillment orchestration]
  D --> F[Keycloak]
  E --> H[Tomcat: Clients + Tickets SOAP + Rating + Booking + Payments]
  H --> M[Mule ESB REST adapter]
  M --> H
  P --> H
  F --> G
  G --> M
  F --> H
```

## API path strategy

Most controller mappings contain only `/api/v1/...`. Tickets is the exception: its Tomcat WAR exposes a SOAP endpoint at `/ws/tickets`, while Mule preserves the former REST contract. The WAR filename determines the Tomcat context path:

- Client Service: `/client-service-v1.0.0/api/v1/...`
- Tickets SOAP Service: `/ticket-service-v1.0.0/ws/tickets`
- Booking Service: `/booking-service-v1.0.0/api/v1/...`
- Payments Service: `/payments-service-v1.0.0/api/v1/...`
- Legacy standalone files are retained but are outside the current SOAP/Mule deployment scope.

For inter-service calls, `ServiceUrlResolver` selects an instance through Spring Cloud LoadBalancer. Existing consumers continue resolving service ID `tickets-service`; this ID now points to Mule instances, so their REST code and contracts remain unchanged. Mule discovers healthy `tickets-soap-service` instances through Consul and balances SOAP requests across them. APISIX routes public Tickets REST requests to Mule and continues routing every other service directly as before.

## Data ownership

Each service owns its database. Ticket Service stores ticket rows by `(trip_id, carriage_id, carriage_seat_id)` and enforces uniqueness for that combination. `trip_id` and `carriage_id` are scalar references to Scheduling and Railway Catalog; there are no cross-service foreign keys. Ticket age categories and benefits are not ticket service classes; those are handled during purchase.

Client Service owns client profiles, passengers, documents and cart data. `cart_operations` persists idempotent checkout clear/restore results. Orders token-relays the user JWT for checkout-context reads; cart mutations require the dedicated `rb:clientsSrv:internalUse` service-account role. `ticket_id` in the cart is an external identifier and intentionally has no foreign key into another service's database. Booking availability is queried through the Booking Service when cart operations need it; adding an item to the cart does not reserve a seat.

## Security model

Keycloak authenticates users. APISIX is the public gateway. Spring Security in each service independently checks its own realm role:

- Client Service: `rb:clientsSrv:baseUse`
- Ticket Service: `rb:ticketsSrv:baseUse`
- Booking Service: `rb:bookingSrv:baseUse`
- Rating Service: `rb:ratingSrv:baseUse`
- Orders Service (planned): `rb:ordersSrv:baseUse`
- Payments Service: `rb:paymentsSrv:baseUse`

The public Tickets dictionary endpoint `GET /api/v1/tickets/ticket-types` is exposed by Mule and forwarded to the public SOAP operation. Other Tickets SOAP operations enforce the existing Tickets realm roles. Resource ownership must be enforced in the owning service using the verified JWT subject, never a caller-supplied user ID.

The `apisix` OIDC client is intended for Authorization Code flow with PKCE. `railbooking-cli` remains a development-only client for direct API testing. The seeded test account receives the base-use roles for all current and planned services.


## Transaction policy

Client, Ticket, Rating and Payments services execute repository operations through the shared `Backend/Common` transaction executor. Booking event transitions use the same executor at `SERIALIZABLE` isolation; multi-ticket transitions lock ticket rows in sorted UUID order and commit all ticket changes, histories and Outbox records together. Transactions use PostgreSQL `SERIALIZABLE` isolation and `REQUIRES_NEW` propagation. Serialization failures (`40001`) and deadlocks (`40P01`) are retried up to two times after the initial attempt. Remote service calls remain outside database transactions. See [Transactions, DTOs and request validation](TRANSACTIONS-VALIDATION.md).

## Booking lifecycle and messaging

Booking owns `bookingdb`. A booking row is created only when a booking command first arrives; availability reads treat a missing row as `FREE`. `bookings.last_status_id` is the current-state read model, while `booking_histories` stores every transition and the originating order ID. `booking_order_cancellations` stores durable cancellation tombstones so a delayed booking request cannot acquire tickets after compensation. Inbox and Outbox use a shared processing-state reference table.

Orders will start a Purchase Saga in Conductor after synchronous checkout and snapshot persistence. Conductor sends `BookingRequested`, `CreatePaymentSession`, `BookingConfirmed` and compensation commands through JetStream. Orders remains the source of truth for order status; Payments owns payment/refund state and exposes a development-only payment simulator; Booking owns ticket locks and confirmed reservations. Fulfillment runs as a separate workflow after `BOOKING_SUCCESS`; document generation or notification failures do not undo a completed purchase. Each multi-ticket transition is all-or-nothing. A configurable 30-minute default lock is released by a scheduled worker; confirmation and expiration serialize on the same booking rows, so an expired lock cannot become booked later.

The NATS listener first commits the message to Inbox and only then acknowledges JetStream. Inbox processing, Outbox publishing and expired-lock cleanup run as separate scheduled tasks on a four-thread scheduler. The Outbox publisher sets `Nats-Msg-Id` to the event ID; database idempotency remains necessary because JetStream deduplication is time-windowed.


See [Orders & Payments contracts](ORDERS-PAYMENTS.md) for the target database schemas, REST/NATS contracts, compensation ordering, and required changes to Clients and Booking.
