# Transactions, DTOs and request validation

## Serializable transactions

Repository operations in `client-service`, `tickets-service`, `booking-service`, `rating-service`, `payments-service` and `orders-service` are executed through the shared `Backend/Common` `SerializableTransactionExecutor`.

- Both reads and writes use PostgreSQL `SERIALIZABLE` isolation.
- Each attempt uses a separate `REQUIRES_NEW` transaction. A failed attempt is rolled back before the next attempt starts.
- The executor makes at most three attempts in total.
- It retries only PostgreSQL serialization failures (`40001`) and deadlocks (`40P01`), waiting 50 ms and then 100 ms before the subsequent attempts.
- Other database errors are propagated immediately; they are not retried.
- DTO mapping for ticket reads is performed inside the transaction, so lazy entity relations are not accessed after the transaction ends.
- Incoming JSON parsing and structural validation are performed before opening a business transaction. Transactional code receives validated DTOs or already parsed values; it does not parse raw JSON payloads.

The Client Service already used an executor before this change. Its retry detection was tightened to inspect nested SQL exceptions, and `REQUIRES_NEW` was added to guarantee a fresh transaction per attempt. Ticket Service now uses the same transaction policy for ticket lookups and ticket type dictionary reads.

Network calls to other services are not performed inside a database transaction. For example, the cart checks ticket availability through Booking Service between its serializable read and write transactions. This avoids holding a database transaction open while waiting for a remote service.

## Shared backend module

`Backend/Common` is a Maven module consumed by all backend services. It contains:

- `SerializableTransactionExecutor` — common `SERIALIZABLE` transaction/retry implementation.
- `ServiceUrlResolver` — shared Consul and Spring Cloud LoadBalancer URL resolution.
- `ConsulExternalTomcatRegistration` — common Consul registration for WAR deployments in external Tomcat.
- `RestClientConfiguration` — shared `RestClient.Builder` bean.
- `ApiErrorResponse` and `ApiFieldError` — common API error response models.

The module is imported explicitly by every Spring Boot application through `CommonConfiguration`; services do not scan each other’s package trees.

## DTO organization

Request and response DTOs are no longer declared as records or nested inside controllers. They are regular Java classes using Lombok `@Data`, `@NoArgsConstructor` and `@AllArgsConstructor`. Each DTO field has a Russian `@Schema(description = "...")` description for Swagger UI.

- Client Service DTOs are separate files in `com.fuzis.railbooking.dto`.
- Ticket Service DTOs are separate files in `com.fuzis.railbooking.tickets.dto`. Booking Service uses small Java records in `com.fuzis.railbooking.booking.dto`.
- Controllers handle HTTP binding and validation; services return DTOs or map entities to DTOs within their transaction boundaries.

## Request validation

Client Service validates request bodies before service logic runs. Unknown JSON properties are rejected instead of silently ignored:

- Phone values are optional, limited to 32 characters and must match the accepted phone format.
- Passenger first and last names are required on creation, limited to 100 characters and accept Unicode letters with spaces and common name separators. Leading/trailing separators and digits are rejected.
- Optional passenger name fields are validated when supplied; empty strings are rejected.
- Birth dates cannot be in the future.
- Benefit IDs, document type IDs and passenger IDs must be positive.
- Nested passenger document requests are validated, and the document payload is additionally checked against the JSON Schema configured for the selected document type.
- A passenger update cannot set `benefitId` and `clearBenefit=true` together.
- Cart requests require a ticket UUID and a positive passenger ID.

Ticket Service requires positive `tripId`, `carriageId` and, when supplied, `carriageSeatId` query parameters. Ticket IDs must be valid UUIDs. Booking batch availability requests require 1–200 unique, non-null UUIDs.

## Error responses

Validation errors use a stable response shape and do not include rejected values:

```json
{
  "message": "Request validation failed",
  "errors": [
    {
      "field": "firstName",
      "message": "must not be blank"
    }
  ]
}
```

Malformed JSON, invalid path/query parameter values and method-parameter validation failures return a generic `400` response. Database integrity conflicts return `409` with the generic message `Request conflicts with existing data`; exhausted serialization/deadlock retries return `409` with a generic concurrent-update message. SQL constraint names, table names and database exception messages are not returned to the caller.

Spring Boot's default error response is also configured not to include exception messages, binding details or stack traces. Authentication and authorization errors retain Spring Security's `401` and `403` behavior.

## Debug logging

The current APISIX `consul-context-path` plugin does not contain request-level debug logging. It emits error logs only when Consul lookup or selected-instance metadata resolution fails. No extra debug flag is needed until diagnostic logging is reintroduced.

## Booking transaction rules

Booking event processing uses the shared `SerializableTransactionExecutor` (`SERIALIZABLE`, up to three attempts). Ticket IDs are sorted before rows are locked. A booking, payment confirmation or refund changes the full ticket set in one transaction; current states, history entries, Outbox response and Inbox processing status commit together. Reservation expiry is grouped by originating order so a multi-ticket reservation is released as one operation. The scheduler locks booking rows before releasing them, and payment confirmation checks the lock expiry while holding the same row locks.

Inbox and Outbox claiming use PostgreSQL `FOR UPDATE SKIP LOCKED` in short `READ COMMITTED` transactions. The claim is committed before business processing or NATS publishing. Stale PROCESSING leases are returned to RETRY; after ten failed attempts a message is marked FAILED for inspection. The event envelope and command payload are parsed and validated before the Serializable business transaction. Outbox event JSON is assembled directly as a JSON tree without serializing it to text and parsing it back.

## Orders transaction rules

Orders performs all downstream HTTP calls before opening the local checkout transaction. It validates the complete checkout context, ticket data, prices and Booking availability first; the serializable transaction then persists the order and all immutable snapshots together with the workflow-start Outbox row. Conductor HTTP callbacks use separate short serializable transactions. Cart clear/restore calls are outside Orders transactions and are idempotent in Clients.

The Conductor publisher claims Outbox rows in a short serializable transaction, commits the claim, starts the workflow outside the transaction using Conductor's idempotency key, and records the returned workflow ID in a subsequent transaction. The 10-minute CREATED recovery threshold only fails an order when workflow start has exhausted its retries.

## Payments transaction rules

Payments parses NATS envelopes into command DTOs before opening a business transaction. Inbox payloads remain JSONB for diagnostics and SQL inspection, but the worker reads them through a projection that returns `payload::text`; the stored command is deserialized only after the Inbox read transaction has completed. Session, attempt, cancellation and expiry transactions therefore work with typed command data rather than parsing JSON while holding row locks. Payment session creation and cancellation serialize through a per-order control row, so a cancellation tombstone created before a delayed create command prevents a late payment session from being opened.

Clients cart restoration follows the same boundary: UUIDs, passenger IDs and timestamps are parsed before the transaction; the transaction performs ownership checks, idempotency checks and persistence only.
