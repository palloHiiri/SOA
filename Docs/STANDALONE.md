# Standalone backend deployment

Standalone mode runs every backend as an independent Spring Boot executable JAR with its embedded Tomcat. It does not use the shared external Tomcat and does not add a servlet context path: each service is mounted at `/`. The existing `docker-compose.yml` remains the external-Tomcat deployment.

## Start

Use the same `.env` file as the regular deployment. The standalone compose file is self-contained and has its own Compose project name and volumes.

```bash
docker compose -p railway-platform-standalone -f docker-compose.standalone.yml config
docker compose -p railway-platform-standalone -f docker-compose.standalone.yml up -d --build
```

Stop it with:

```bash
docker compose -p railway-platform-standalone -f docker-compose.standalone.yml down
```

The standalone stack uses a dedicated Compose project (`railway-platform-standalone`), network and volumes, so it does not reuse the Tomcat deployment data. Stop the other stack before starting this one because both modes publish the same host ports for infrastructure and APISIX. Do not add `-v` unless you intend to delete the standalone data.

## Backend access and unified Swagger UI

Backend containers do not publish host ports. They are reachable only inside the Docker network through APISIX and internal service discovery. APISIX is available at `http://localhost:9080`; the frontend remains at the same address as in the regular compose stack.

Open the unified Swagger UI at **http://localhost:8099**. It contains a service selector with the independent OpenAPI documents for all ten backends. The specifications are intentionally not merged into one synthetic OpenAPI document: services may reuse schema names and have independent authentication requirements. Swagger UI switches between their original specifications while keeping each backend's own API contract.

OpenAPI endpoints allow cross-origin GET requests from both `http://localhost:8099` and `http://127.0.0.1:8099`, so either hostname can be used to open the local UI.

## Tickets HAProxy

In standalone mode, all Tickets API and OpenAPI traffic follows this path:

```text
APISIX -> haproxy -> tickets-service replicas
```

APISIX discovers only the `haproxy` service in Consul. HAProxy registers itself in Consul under that service name and discovers healthy `tickets-service` instances through Consul DNS SRV records. It balances requests with round-robin and checks each replica at `/actuator/health/readiness`. HAProxy's own `/health` endpoint is used by Consul and APISIX health checks. There is no direct APISIX-to-Tickets route in standalone mode.

To scale Tickets to three replicas:

```bash
docker compose -p railway-platform-standalone -f docker-compose.standalone.yml up -d --scale tickets-service=3 tickets-service
```

The replicas register as separate Consul instances; HAProxy refreshes the SRV records and updates its server pool without publishing any backend host ports.

## Context path and Consul

The standalone profile is `docker`, without `tomcat`. Each service instance registers in Consul with a unique instance ID, its container IP and port `8080`; it does not publish Tomcat's `contextPath` metadata. Internal service calls use Docker DNS or Consul discovery and root-relative paths. Tomcat-specific `application-tomcat.yml` files and the existing Tomcat compose remain unchanged.
