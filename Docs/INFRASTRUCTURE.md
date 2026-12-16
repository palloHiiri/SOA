# Infrastructure and operations

## Services and ports

| Component | Host port | Purpose |
|---|---:|---|
| APISIX proxy | 9080 | Public HTTP gateway |
| APISIX Admin API / UI | 9180 | Local route administration |
| Keycloak | 8081 | OIDC endpoints and login UI |
| Consul | 8500 | Service discovery UI/API |
| etcd | 2379 | APISIX configuration store |
| Redis | 6379 | APISIX session and rate-limit infrastructure |
| PostgreSQL | 5433 → 5432 | `clientsdb`, `ticketsdb`, `ratingdb`, `bookingdb`, `ordersdb`, `paymentsdb`, `conductordb`, `keycloak` |
| NATS JetStream | 4222 / 8222 | Durable event transport and monitoring |
| NUI | 31312 | NATS management UI |
| Tomcat | internal 8080 | Backend WAR applications; Tickets is SOAP-only at `/ticket-service-v1.0.0/ws/tickets` |
| Mule ESB | internal 8081 | REST adapter for Tickets; registered in Consul as `tickets-service` |
| Frontend (internal) | — | React SPA served by Nginx behind APISIX |

Backend applications run in the same Tomcat process but have independent Spring contexts, connection pools and databases. Their WAR context paths are versioned. Tickets registers in Consul as `tickets-soap-service` with its Tomcat `contextPath`. Mule registers as `tickets-service` and exposes the previous Tickets REST contract. Mule discovers healthy SOAP instances through Consul; APISIX and existing backend REST clients discover Mule through the `tickets-service` service ID.

## Environment

Copy `.env.example` to `.env`. The file is ignored by Git. Set all database and infrastructure passwords before sharing or deploying the stack. `TEST_USER_USERNAME` and `TEST_USER_PASSWORD` are substituted into the Keycloak realm import template.

The development test user has a stable Keycloak subject (`8b8b0e6e-0a25-4e66-a2e8-2c5f7c3b9a10`) and belongs to the `rb:base_user` group. That group grants the base-use roles for Clients, Tickets, Booking, Rating, Orders and Payments and is configured as a default group for new Keycloak registrations. The same subject is inserted into `clientsdb` by a Liquibase test-data migration, so no separate database patcher is necessary.

## Startup order

1. Consul, etcd, Redis and PostgreSQL start.
2. The `postgres-bootstrap` service creates `clientsdb`, `ticketsdb`, `ratingdb`, `bookingdb`, `ordersdb`, `paymentsdb`, `conductordb` and the Keycloak database, plus separate application and migration roles. It is the single authoritative database bootstrap; Liquibase owns all service schemas.
3. After bootstrap, Liquibase applies service schema migrations and development test data, while Keycloak starts and imports the templated `railbooking` realm on initial realm creation.
4. `keycloak-group-bootstrap` idempotently ensures that `rb:base_user` exists, carries the six base-use realm roles and is a default group. APISIX waits for this step and for its configuration store to become healthy.
5. The static frontend starts inside the backend network; `apisix-bootstrap` installs protected API routes, public reference-data routes, the browser OIDC route (`/auth/*`) and the low-priority frontend fallback (`/*`).
6. The NATS provisioner imports JetStream streams and durable consumers from JSON files. Conductor registers its demo workflow and all event handlers, then `conductor-nats-ready` waits for the configured Booking and Payments result consumers before Tomcat starts.
7. Mule starts after Tomcat is healthy, discovers the SOAP Tickets service in Consul and registers its REST adapter as `tickets-service`. APISIX route bootstrap waits for the Mule health check.

The PostgreSQL bootstrap service runs after the server becomes healthy and repairs missing roles/databases in an existing volume. Liquibase changelogs are tracked per database and are safe to run again.

Keycloak's `--import-realm` does not overwrite a realm that already exists in its PostgreSQL database. The separate `keycloak-group-bootstrap` step is deliberately idempotent: it applies the `rb:base_user` group, its role mappings and the default-group setting to an existing `railbooking` realm without deleting users or clients. Re-run it after a Keycloak reset or realm migration with `docker compose run --rm keycloak-group-bootstrap`. The default user's username/password are templated from `.env` when the realm is imported.

## Authentication

- Browser login/logout: `/auth/login` and `/auth/logout` are full-page navigations handled by the APISIX `openid-connect` plugin with Authorization Code + PKCE. `/auth/login` uses `force_reauthorize` and `prompt=login`, so an explicit login click starts a new authorization request rather than silently reusing a cached APISIX session. The callback is `/auth/oidc/callback`; the SPA never receives or stores the client secret, password or access token.
- Protected `/api/v1/*` routes use `unauth_action: deny`, so unauthenticated `fetch` requests receive `401` instead of being redirected cross-origin to Keycloak. The SPA then offers a top-level navigation to `/auth/login`. This prevents browser CORS from obscuring the authentication response.
- Public reference-data routes remain public and have higher APISIX priority than protected catch-all routes. The static SPA fallback has the lowest priority, so it does not shadow API or auth routes.
- The `/auth/*` and `/*` routes strip `Cookie` and `Authorization` before proxying to the static Nginx frontend. In the pinned APISIX 3.14.1 image, `openid-connect` runs in `rewrite` with priority 2599, while `proxy-rewrite` runs later in the same phase with priority 1008. Therefore OIDC can read/refresh the session cookie and set its response cookie before `proxy-rewrite` removes the incoming cookie from the upstream request. The SPA upstream receives neither the session cookie nor access/ID-token headers. Protected API routes remove only `Cookie`, preserving the APISIX-generated `Authorization: Bearer …` header for backend JWT and role validation.
- Postman/development: the `railbooking-cli` client is retained for direct token testing.
- Backend services independently validate JWTs and enforce their own realm role. APISIX authentication does not replace service-side authorization; the frontend performs no role checks.

For a local Postman/direct-token test, the `railbooking-cli` client uses the development-only password grant:

```bash
set -a
. ./.env
set +a
curl -sS -u "railbooking-cli:${KEYCLOAK_CLI_SECRET}" \
  --data-urlencode "grant_type=password" \
  --data-urlencode "username=${TEST_USER_USERNAME}" \
  --data-urlencode "password=${TEST_USER_PASSWORD}" \
  http://localhost:8081/realms/railbooking/protocol/openid-connect/token
```

## Rebuild and operate

```bash
# Start the stack
 docker compose up --build

# Logs
 docker compose logs -f postgres liquibase keycloak apisix nats nats-provisioner tomcat mule-esb

# Reapply the Keycloak default group and APISIX route definitions
 docker compose run --rm keycloak-group-bootstrap
 docker compose run --rm apisix-bootstrap

# An unauthenticated browser-login entry point must return 302 to Keycloak
 curl -sS -D - -o /dev/null http://localhost:9080/auth/login

# Stop while preserving data
 docker compose down

# Destructive local reset: removes PostgreSQL, Consul, etcd, NATS, NUI and Redis data
 docker compose down -v
```

This is a local development setup, not a production deployment. It uses Keycloak `start-dev`, publishes infrastructure ports and uses HTTP.

## NATS and NUI

NATS server settings are kept in `Docker/nats/config/nats.conf`. JetStream resources are declarative JSON files under `Docker/nats/streams` and `Docker/nats/consumers`; the one-shot `nats-provisioner` creates or updates them before application services start. `RAILWAY_EVENTS` holds command subjects and observer events consumed by service-owned durable pull consumers. `RAILWAY_ORDERS_BOOKING_REQUESTED` is a dedicated stream for the reservation command. Conductor JSM event-handler result subjects are intentionally excluded from `RAILWAY_EVENTS`: Conductor creates a dedicated stream for each subscribed result subject, and JetStream streams cannot overlap subjects. The event handlers are registered from `Docker/Conductor/events/*.json`. Durable pull consumers use explicit acknowledgements.

NUI uses the pinned `ghcr.io/nats-nui/nui:0.9.3` image. Open it at `http://localhost:31312` and add a connection to `nats://nats:4222` (from inside the Compose network). From a browser on the host, the NATS server address is `nats://localhost:4222`. NUI is a community management UI, not an authentication boundary; do not expose it to untrusted networks.

The Booking Service receives JetStream messages into its database Inbox and acknowledges NATS only after the Inbox insert commits. Separate scheduled workers process Inbox rows, publish Outbox rows and release expired reservation locks. The scheduler intervals default to 10 seconds and are configurable through `BOOKING_*` environment variables / `application.yml`.


## Conductor OSS

Conductor OSS `3.33.0` is added as a separate orchestration backend. The dedicated `ORDERS_CONDUCTOR_API_KEY` is configured in `.env` and exposed to the Tomcat environment for the future Orders service; Orders will pass it as a private workflow input for Conductor HTTP tasks. Its configuration and the `ticket_booking` demo workflow are in `Docker/Conductor`. It uses the dedicated `conductordb` database, the existing Redis instance for execution locks, and NATS JetStream for Booking integration. Tomcat waits until the Conductor result consumer is registered before starting, avoiding loss of completion events during startup. UI: `http://localhost:5001`; REST API: `http://localhost:8083`.


## Orders and Payments infrastructure foundation

`ordersdb` and `paymentsdb` use dedicated runtime and Liquibase migrator roles. The PostgreSQL bootstrap creates both databases; the Liquibase runner applies `Database/orders/changelog.yaml` and `Database/payments/changelog.yaml`. Orders and Payments are deployed as WAR applications and register in Consul; APISIX exposes protected routes for `/api/v1/orders*` and `/api/v1/payments*`. Keycloak has Orders/Payments realm roles and service-account clients. The Orders service account also has the dedicated `rb:clientsSrv:internalUse` role for cart mutations.

JetStream command consumers for Booking cancellation, Payments session creation/cancellation, Template Engine generation and Notification delivery are declared under `Docker/nats/consumers`. Result subjects used by Conductor event handlers are not manually added to `RAILWAY_EVENTS`; Conductor provisions their dedicated streams. See [Orders & Payments contracts](ORDERS-PAYMENTS.md) for the subject matrix and event envelope.


## Tickets SOAP and Mule integration

The Tomcat deployment contains the SOAP-only Tickets WAR. Its WSDL is exposed at `http://localhost:9080` through the public gateway only if a dedicated route is configured; inside the Docker network, the endpoint is discovered through Consul service `tickets-soap-service`. Mule Kernel Community 4.9.0 runs the REST adapter on port 8081 and registers itself under the legacy service ID `tickets-service`. This preserves existing Booking, Rating and Orders REST clients without modifying their contracts or protocol.

Mule XML/DataWeave flows perform the REST/JSON ↔ SOAP/XML mapping and SOAP transport. A small Mule Java Module helper resolves passing `tickets-soap-service` instances from Consul for each call and selects an instance round-robin. APISIX and Spring Cloud LoadBalancer use Consul's `tickets-service` instances to distribute REST traffic across Mule replicas. To run two Mule instances, use `docker compose up -d --scale mule-esb=2`; no fixed `container_name` is configured.
