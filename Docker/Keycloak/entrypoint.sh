#!/bin/bash
set -euo pipefail

: "${KEYCLOAK_CLIENT_SECRET:?KEYCLOAK_CLIENT_SECRET is required}"
: "${KEYCLOAK_CLI_SECRET:?KEYCLOAK_CLI_SECRET is required}"
: "${BOOKING_TICKETS_CLIENT_SECRET:?BOOKING_TICKETS_CLIENT_SECRET is required}"
: "${RATING_TICKETS_CLIENT_SECRET:?RATING_TICKETS_CLIENT_SECRET is required}"
: "${ORDERS_SERVICE_CLIENT_SECRET:?ORDERS_SERVICE_CLIENT_SECRET is required}"
: "${PAYMENTS_SERVICE_CLIENT_SECRET:?PAYMENTS_SERVICE_CLIENT_SECRET is required}"
: "${TEST_USER_USERNAME:?TEST_USER_USERNAME is required}"
: "${TEST_USER_PASSWORD:?TEST_USER_PASSWORD is required}"
: "${APISIX_PUBLIC_URL:?APISIX_PUBLIC_URL is required}"

json_escape() {
  local value="$1"
  value=${value//\\/\\\\}
  value=${value//\"/\\\"}
  value=${value//$'\n'/\\n}
  value=${value//$'\r'/\\r}
  value=${value//$'\t'/\\t}
  printf '%s' "$value"
}

sed_escape() {
  local value="$1"
  value=${value//\\/\\\\}
  value=${value//&/\\&}
  value=${value//|/\\|}
  printf '%s' "$value"
}

CLIENT_SECRET=$(sed_escape "$(json_escape "$KEYCLOAK_CLIENT_SECRET")")
CLI_SECRET=$(sed_escape "$(json_escape "$KEYCLOAK_CLI_SECRET")")
BOOKING_TICKETS_SECRET=$(sed_escape "$(json_escape "$BOOKING_TICKETS_CLIENT_SECRET")")
RATING_TICKETS_SECRET=$(sed_escape "$(json_escape "$RATING_TICKETS_CLIENT_SECRET")")
ORDERS_SERVICE_SECRET=$(sed_escape "$(json_escape "$ORDERS_SERVICE_CLIENT_SECRET")")
PAYMENTS_SERVICE_SECRET=$(sed_escape "$(json_escape "$PAYMENTS_SERVICE_CLIENT_SECRET")")
TEST_USERNAME=$(sed_escape "$(json_escape "$TEST_USER_USERNAME")")
TEST_PASSWORD=$(sed_escape "$(json_escape "$TEST_USER_PASSWORD")")
APISIX_URL=$(sed_escape "$APISIX_PUBLIC_URL")

mkdir -p /opt/keycloak/data/import
sed \
  -e "s|__KEYCLOAK_CLIENT_SECRET__|${CLIENT_SECRET}|g" \
  -e "s|__KEYCLOAK_CLI_SECRET__|${CLI_SECRET}|g" \
  -e "s|__BOOKING_TICKETS_CLIENT_SECRET__|${BOOKING_TICKETS_SECRET}|g" \
  -e "s|__RATING_TICKETS_CLIENT_SECRET__|${RATING_TICKETS_SECRET}|g" \
  -e "s|__ORDERS_SERVICE_CLIENT_SECRET__|${ORDERS_SERVICE_SECRET}|g" \
  -e "s|__PAYMENTS_SERVICE_CLIENT_SECRET__|${PAYMENTS_SERVICE_SECRET}|g" \
  -e "s|__TEST_USER_USERNAME__|${TEST_USERNAME}|g" \
  -e "s|__TEST_USER_PASSWORD__|${TEST_PASSWORD}|g" \
  -e "s|__APISIX_PUBLIC_URL__|${APISIX_URL}|g" \
  /opt/keycloak/realm-template/railbooking-realm.json \
  > /opt/keycloak/data/import/railbooking-realm.json

echo "Starting Keycloak with HTTP test-server settings; realm reconciliation runs after readiness"
exec /opt/keycloak/bin/kc.sh "$@"
