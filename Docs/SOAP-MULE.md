# Tickets SOAP and Mule ESB integration

## Runtime topology

- `ticket-service-v1.0.0.war` runs in the existing external Tomcat 10.1 container.
- Tickets exposes SOAP 1.1 document/literal operations at `/ticket-service-v1.0.0/ws/tickets` and publishes its WSDL at `/ticket-service-v1.0.0/ws/tickets.wsdl`.
- The SOAP application registers in Consul as `tickets-soap-service`; its instance metadata contains `contextPath=/ticket-service-v1.0.0`.
- Mule Kernel Community 4.9.0 runs the REST adapter on port 8081 and registers in Consul as `tickets-service`.
- APISIX sends the public Tickets REST paths to `tickets-service`. Booking, Rating and Orders continue to resolve `tickets-service` with their existing Spring Cloud LoadBalancer integration. They do not know that the service is Mule.
- Mule resolves healthy `tickets-soap-service` instances from Consul and selects them round-robin.

## REST compatibility contract

Mule exposes the existing Tickets REST paths:

- `GET /api/v1/tickets`
- `GET /api/v1/tickets/{ticketId}`
- `POST /api/v1/tickets/bulk`
- `POST /api/v1/tickets/batch-check`
- `GET /api/v1/tickets/ticket-types`
- `GET /api/v1/tickets/search`
- `POST /api/v1/tickets/trips/{id}/publish`

The adapter forwards the Authorization header to SOAP. It does not access PostgreSQL, call other business services, reserve seats, calculate prices or implement ticket rules.

## Mule implementation

- REST route selection, JSON-to-SOAP request construction, SOAP response mapping and HTTP error serialization are implemented in Mule XML/DataWeave.
- SOAP XML collections are normalized before mapping because one XML child can be read as an object while repeated children are read as an array. REST collection responses therefore remain arrays for both single-result and multi-result responses.
- The Java Module is used only by `ConsulServiceResolver` to resolve a healthy SOAP instance; the former Java REST/SOAP bridge is not used.

## SOAP operations

The WSDL defines `getTicketTypes`, `getTicketById`, `getTicketsByTripAndCarriage`, `getTicketsBulk`, `batchCheckTickets`, `searchTrips` and `publishTripTickets`. All messages use SOAP 1.1, document style and literal body encoding.

## Local startup

```bash
docker compose up --build
```

To start two Mule adapter instances:

```bash
docker compose up -d --scale mule-esb=2
```

Check Consul:

- `tickets-service` should contain the Mule instance(s).
- `tickets-soap-service` should contain the Tickets Tomcat application instance(s).

Check health and WSDL from inside the Docker network:

```bash
docker compose exec mule-esb curl -fsS http://127.0.0.1:8081/health
docker compose exec mule-esb curl -fsS http://consul:8500/v1/health/service/tickets-soap-service?passing=true
docker compose exec tomcat curl -fsS http://127.0.0.1:8080/ticket-service-v1.0.0/ws/tickets.wsdl
```

The external runtime build and live SOAP round-trip still need to be verified on a machine with Docker and Maven. The current development environment used to prepare this checkpoint did not have either executable available.
