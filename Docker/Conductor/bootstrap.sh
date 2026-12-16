#!/bin/sh
set -eu

BASE_URL="${CONDUCTOR_URL:-http://conductor:8080}"
: "${ORDERS_CONDUCTOR_API_KEY:?ORDERS_CONDUCTOR_API_KEY is required}"

until curl -fsS "$BASE_URL/actuator/health" >/dev/null 2>&1; do
  echo "Waiting for Conductor API..."
  sleep 3
done

for workflow in ticket-booking ticket-purchase-compensation ticket-purchase ticket-fulfillment-failure ticket-fulfillment; do
  echo "Registering workflow ${workflow}..."
  sed "s|__ORDERS_CONDUCTOR_API_KEY__|$ORDERS_CONDUCTOR_API_KEY|g" "/conductor/workflows/${workflow}.json" > "/tmp/${workflow}.json"
  curl -fsS -o /dev/null -X POST "$BASE_URL/api/metadata/workflow/validate" \
    -H "Content-Type: application/json" \
    --data-binary "@/tmp/${workflow}.json"
  { printf '['; cat "/tmp/${workflow}.json"; printf ']'; } > "/tmp/${workflow}-array.json"
  curl -fsS -o /dev/null -X PUT "$BASE_URL/api/metadata/workflow" \
    -H "Content-Type: application/json" \
    --data-binary "@/tmp/${workflow}-array.json"
done

for event_file in /conductor/events/*.json; do
  event_name=$(sed -n 's/.*"name"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p' "$event_file" | head -n 1)

  if [ -z "$event_name" ]; then
    echo "Cannot determine event handler name from $(basename "$event_file")" >&2
    exit 1
  fi

  echo "Registering event handler ${event_name}..."
  curl -fsS -o /dev/null -X DELETE "$BASE_URL/api/event/$event_name" || true
  curl -fsS -o /dev/null -X POST "$BASE_URL/api/event" \
    -H "Content-Type: application/json" \
    --data-binary "@$event_file"
done

echo "Conductor definitions are ready"
