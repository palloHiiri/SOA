#!/bin/sh
set -eu

: "${APISIX_ADMIN_KEY:?APISIX_ADMIN_KEY is required}"
: "${KEYCLOAK_CLIENT_SECRET:?KEYCLOAK_CLIENT_SECRET is required}"
: "${APISIX_SESSION_SECRET:?APISIX_SESSION_SECRET is required}"
: "${APISIX_PUBLIC_URL:?APISIX_PUBLIC_URL is required}"

case "$KEYCLOAK_CLIENT_SECRET$APISIX_SESSION_SECRET$APISIX_ADMIN_KEY" in
  *[!A-Za-z0-9_-]*)
    echo "Secrets must contain only letters, digits, underscores, or hyphens" >&2
    exit 1
    ;;
esac

APISIX_BACKEND_MODE="${APISIX_BACKEND_MODE:-tomcat}"

case "$APISIX_BACKEND_MODE" in
  tomcat|standalone)
    ;;
  *)
    echo "APISIX_BACKEND_MODE must be 'tomcat' or 'standalone'" >&2
    exit 1
    ;;
esac

mkdir -p /tmp/routes
cp -R /routes/. /tmp/routes/

if [ "$APISIX_BACKEND_MODE" = "standalone" ]; then
  for route_file in /tmp/routes/*.json /tmp/routes/*.template; do
    [ -f "$route_file" ] || continue
    sed -i 's|"/[a-z-]*-service-v1\.0\.0/actuator/health/readiness"|"/actuator/health/readiness"|g' "$route_file"
  done
fi

if [ "$APISIX_BACKEND_MODE" = "standalone" ]; then
  for route_file in \
    /tmp/routes/tickets-service-v1.json.template \
    /tmp/routes/tickets-reference-data.json \
    /tmp/routes/openapi-tickets-service.json; do
    sed -i 's/"service_name": "tickets-service"/"service_name": "haproxy"/g' "$route_file"
  done

  sed -i 's|"/actuator/health/readiness"|"/health"|g' \
    /tmp/routes/tickets-service-v1.json.template \
    /tmp/routes/tickets-reference-data.json
fi

for route_file in /tmp/routes/*.json /tmp/routes/*.template; do
  [ -f "$route_file" ] || continue
  sed -i "s|__APISIX_PUBLIC_URL__|$APISIX_PUBLIC_URL|g" "$route_file"
done

until curl -fsS -H "X-API-KEY: $APISIX_ADMIN_KEY" \
  http://apisix:9180/apisix/admin/routes >/dev/null; do
  sleep 3
done

sed \
  -e "s|__KEYCLOAK_CLIENT_SECRET__|$KEYCLOAK_CLIENT_SECRET|g" \
  -e "s|__APISIX_SESSION_SECRET__|$APISIX_SESSION_SECRET|g" \
  /tmp/routes/client-service-v1.json.template > /tmp/client-service-v1.json

sed \
  -e "s|__KEYCLOAK_CLIENT_SECRET__|$KEYCLOAK_CLIENT_SECRET|g" \
  -e "s|__APISIX_SESSION_SECRET__|$APISIX_SESSION_SECRET|g" \
  /tmp/routes/tickets-service-v1.json.template > /tmp/tickets-service-v1.json

sed \
  -e "s|__KEYCLOAK_CLIENT_SECRET__|$KEYCLOAK_CLIENT_SECRET|g" \
  -e "s|__APISIX_SESSION_SECRET__|$APISIX_SESSION_SECRET|g" \
  /tmp/routes/booking-service-v1.json.template > /tmp/booking-service-v1.json

curl --fail-with-body -sS -X PUT http://apisix:9180/apisix/admin/routes/client-service-v1 \
  -H "X-API-KEY: $APISIX_ADMIN_KEY" \
  -H 'Content-Type: application/json' \
  --data-binary @/tmp/client-service-v1.json

curl --fail-with-body -sS -X PUT http://apisix:9180/apisix/admin/routes/client-document-types \
  -H "X-API-KEY: $APISIX_ADMIN_KEY" \
  -H 'Content-Type: application/json' \
  --data-binary @/tmp/routes/client-document-types.json

curl --fail-with-body -sS -X PUT http://apisix:9180/apisix/admin/routes/client-benefit-types \
  -H "X-API-KEY: $APISIX_ADMIN_KEY" \
  -H 'Content-Type: application/json' \
  --data-binary @/tmp/routes/client-benefit-types.json

curl --fail-with-body -sS -X PUT http://apisix:9180/apisix/admin/routes/tickets-service-v1 \
  -H "X-API-KEY: $APISIX_ADMIN_KEY" \
  -H 'Content-Type: application/json' \
  --data-binary @/tmp/tickets-service-v1.json

curl --fail-with-body -sS -X PUT http://apisix:9180/apisix/admin/routes/tickets-reference-data \
  -H "X-API-KEY: $APISIX_ADMIN_KEY" \
  -H 'Content-Type: application/json' \
  --data-binary @/tmp/routes/tickets-reference-data.json


sed \
  -e "s|__KEYCLOAK_CLIENT_SECRET__|$KEYCLOAK_CLIENT_SECRET|g" \
  -e "s|__APISIX_SESSION_SECRET__|$APISIX_SESSION_SECRET|g" \
  /tmp/routes/rating-service-v1.json.template > /tmp/rating-service-v1.json

sed \
  -e "s|__KEYCLOAK_CLIENT_SECRET__|$KEYCLOAK_CLIENT_SECRET|g" \
  -e "s|__APISIX_SESSION_SECRET__|$APISIX_SESSION_SECRET|g" \
  /tmp/routes/orders-service-v1.json.template > /tmp/orders-service-v1.json

sed \
  -e "s|__KEYCLOAK_CLIENT_SECRET__|$KEYCLOAK_CLIENT_SECRET|g" \
  -e "s|__APISIX_SESSION_SECRET__|$APISIX_SESSION_SECRET|g" \
  /tmp/routes/payments-service-v1.json.template > /tmp/payments-service-v1.json

curl --fail-with-body -sS -X PUT http://apisix:9180/apisix/admin/routes/booking-service-v1 \
  -H "X-API-KEY: $APISIX_ADMIN_KEY" \
  -H 'Content-Type: application/json' \
  --data-binary @/tmp/booking-service-v1.json

curl --fail-with-body -sS -X PUT http://apisix:9180/apisix/admin/routes/rating-currencies \
  -H "X-API-KEY: $APISIX_ADMIN_KEY" \
  -H 'Content-Type: application/json' \
  --data-binary @/tmp/routes/rating-currencies.json

curl --fail-with-body -sS -X PUT http://apisix:9180/apisix/admin/routes/rating-service-v1 \
  -H "X-API-KEY: $APISIX_ADMIN_KEY" \
  -H 'Content-Type: application/json' \
  --data-binary @/tmp/rating-service-v1.json

curl --fail-with-body -sS -X PUT http://apisix:9180/apisix/admin/routes/booking-states \
  -H "X-API-KEY: $APISIX_ADMIN_KEY" \
  -H 'Content-Type: application/json' \
  --data-binary @/tmp/routes/booking-states.json

curl --fail-with-body -sS -X PUT http://apisix:9180/apisix/admin/routes/booking-change-reasons \
  -H "X-API-KEY: $APISIX_ADMIN_KEY" \
  -H 'Content-Type: application/json' \
  --data-binary @/tmp/routes/booking-change-reasons.json

curl --fail-with-body -sS -X PUT http://apisix:9180/apisix/admin/routes/orders-service-v1 \
  -H "X-API-KEY: $APISIX_ADMIN_KEY" \
  -H 'Content-Type: application/json' \
  --data-binary @/tmp/orders-service-v1.json

curl --fail-with-body -sS -X PUT http://apisix:9180/apisix/admin/routes/payments-service-v1 \
  -H "X-API-KEY: $APISIX_ADMIN_KEY" \
  -H 'Content-Type: application/json' \
  --data-binary @/tmp/payments-service-v1.json


sed \
  -e "s|__KEYCLOAK_CLIENT_SECRET__|$KEYCLOAK_CLIENT_SECRET|g" \
  -e "s|__APISIX_SESSION_SECRET__|$APISIX_SESSION_SECRET|g" \
  -e "s|__APISIX_PUBLIC_URL__|$APISIX_PUBLIC_URL|g" \
  /tmp/routes/auth-frontend.json.template > /tmp/auth-frontend.json

curl --fail-with-body -sS -X PUT http://apisix:9180/apisix/admin/routes/auth-frontend \
  -H "X-API-KEY: $APISIX_ADMIN_KEY" \
  -H 'Content-Type: application/json' \
  --data-binary @/tmp/auth-frontend.json

curl --fail-with-body -sS -X PUT http://apisix:9180/apisix/admin/routes/frontend-static \
  -H "X-API-KEY: $APISIX_ADMIN_KEY" \
  -H 'Content-Type: application/json' \
  --data-binary @/tmp/routes/frontend-static.json

echo "APISIX routes configured"

sed -e "s|__KEYCLOAK_CLIENT_SECRET__|$KEYCLOAK_CLIENT_SECRET|g" -e "s|__APISIX_SESSION_SECRET__|$APISIX_SESSION_SECRET|g" /tmp/routes/fleet-service-v1.json.template > /tmp/fleet-service-v1.json
curl --fail-with-body -sS -X PUT http://apisix:9180/apisix/admin/routes/fleet-service-v1 -H "X-API-KEY: $APISIX_ADMIN_KEY" -H 'Content-Type: application/json' --data-binary @/tmp/fleet-service-v1.json

sed -e "s|__KEYCLOAK_CLIENT_SECRET__|$KEYCLOAK_CLIENT_SECRET|g" -e "s|__APISIX_SESSION_SECRET__|$APISIX_SESSION_SECRET|g" /tmp/routes/schedule-service-v1.json.template > /tmp/schedule-service-v1.json
curl --fail-with-body -sS -X PUT http://apisix:9180/apisix/admin/routes/schedule-service-v1 -H "X-API-KEY: $APISIX_ADMIN_KEY" -H 'Content-Type: application/json' --data-binary @/tmp/schedule-service-v1.json

for route_file in /tmp/routes/openapi-*.json; do
  route_id="$(basename "$route_file" .json)"
  curl --fail-with-body -sS -X PUT "http://apisix:9180/apisix/admin/routes/$route_id" \
    -H "X-API-KEY: $APISIX_ADMIN_KEY" \
    -H 'Content-Type: application/json' \
    --data-binary "@$route_file"
done
