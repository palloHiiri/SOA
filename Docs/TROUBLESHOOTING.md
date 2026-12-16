# Troubleshooting

## Liquibase exits non-zero

Check PostgreSQL, `postgres-bootstrap` and Liquibase logs. The migration container connects as `clients_migrator` or `tickets_migrator`; verify the matching variables in `.env`. Liquibase applies the service changelogs first and the test-data changelogs afterward.

## Tomcat does not start

Tomcat waits for Liquibase to complete successfully. Check `docker compose logs liquibase tomcat`. A schema mismatch is intentionally fatal because both applications use `ddl-auto: validate`. The container builds both WAR files, so a build failure in either service prevents Tomcat from being created.

## Keycloak token is rejected by a backend

The token `iss` claim must equal `http://localhost:8081/realms/railbooking` for this local setup. The JWK set is fetched internally from `http://keycloak:8080/...`. Check the realm name and the required service role in `realm_access.roles`.

## The default test user is missing

Keycloak imports a realm only when it does not already exist. If `railbooking` was created before the test user and Ticket Service role were added, delete the realm in the Keycloak Admin Console and restart Keycloak to import the updated template. This removes realm-local users and clients; use this only for disposable development data. The username and password come from `TEST_USER_USERNAME` and `TEST_USER_PASSWORD` in `.env`.

## APISIX route returns 404

Check `docker compose logs apisix apisix-bootstrap`. Reapply route definitions with `docker compose run --rm apisix-bootstrap`. The public ticket-type route has a higher priority than the protected wildcard ticket route.

## Consul does not show a backend service

Check both WAR readiness endpoints and Consul logs. The service health-check path must include the WAR context path, for example `/ticket-service-v1.0.0/actuator/health/readiness`. The same `contextPath` metadata is used by APISIX and the inter-service URL resolver.

## PostgreSQL connection refused during Liquibase startup

Check `docker compose logs postgres postgres-bootstrap liquibase`. The bootstrap job repairs the application and migrator roles/databases in an existing PostgreSQL volume. Do not delete volumes unless you are willing to lose local database data.

## Orders internal endpoint returns 401 instead of its actual 4xx status

The Orders service has a dedicated API-key security chain for `/internal/api/v1/orders/**`. When an internal controller raises an expected error such as `404 Order not found`, the servlet container performs an `ERROR` dispatch to `/error`. That dispatch must be permitted by the fallback security chain; otherwise JWT authorization can replace the original status with `401`. The fallback chain permits `DispatcherType.ERROR` and the explicit `/error` path, not unauthenticated requests to the protected business endpoints.

## Purchase Saga routes to `booking_unknown` although Booking reports success

For Conductor OSS 3.33.0, do not put an expression such as `${request_booking.output.success}` in the legacy `DECISION.caseValueParam`: that field is treated as the name of a key in the task input map. Use a `SWITCH` task with `evaluatorType: "value-param"`, an `expression` naming one of its `inputParameters`, and resolve the workflow/task output expression in that input parameter. The Purchase, Purchase Compensation and Fulfillment workflow definitions use this supported form.

`BookingEventProcessor` logs the processed command result. `OrdersIntegrationClient` logs dependent-service call durations and applies bounded connect/read timeouts (`ORDERS_INTEGRATION_CONNECT_TIMEOUT`, default `5s`; `ORDERS_INTEGRATION_READ_TIMEOUT`, default `20s`). In the observed retry, `clear-cart` completed successfully in 2,378 ms and Booking returned `success=true`; the failure was the workflow's incorrect conditional routing, not a lost Booking result.


## `conductor-nats-ready` waits forever

Run `python3 Testing/validate_contracts.py` from the project root. Conductor's `jsm:` event handlers use dedicated JetStream streams named from `listenerQueuePrefix` plus the event subject. Their completion subjects must not also be configured in `RAILWAY_EVENTS`; otherwise the shared and dedicated stream definitions conflict. Check `Docker/Conductor/events/*.json`, `Docker/Conductor/conductor.properties`, `Docker/nats/streams/railway-events.json` and `Docker/nats/provisioner/wait-conductor.sh` together. Then inspect `docker compose logs conductor-bootstrap conductor-nats-ready nats-provisioner` and use NATS CLI `stream list` / `consumer info <stream> CONDUCTOR_EVENTS` inside the backend network.

## Templator generates a document but Notification does not send it

Check `notification_deliveries` in `notificationdb`, the Notification Inbox state and Outbox, and `docker compose logs tomcat mailpit`. The two services must receive the same `TEMPLATOR_INTERNAL_API_KEY`; the test suite verifies that the PDF endpoint returns `401` without the header and `200` with the header. SMTP connection/read/write limits are configured in Notification; a transient error is retried with JetStream delayed NAK and bounded backoff. After the last attempt, the fulfillment workflow marks the order fulfillment state `FAILED` but never rolls back its paid Booking. A manual retry endpoint is not included yet.
