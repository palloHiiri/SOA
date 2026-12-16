#!/bin/sh
set -eu

NATS_URL="${NATS_URL:-nats://nats:4222}"

until nats --server "$NATS_URL" server check connection >/dev/null 2>&1; do
  echo "Waiting for NATS..."
  sleep 2
done

ensure_stream() {
  name="$1"
  config="$2"

  if nats --server "$NATS_URL" stream info "$name" >/dev/null 2>&1; then
    nats --server "$NATS_URL" stream edit "$name" --config "$config" --force
  else
    nats --server "$NATS_URL" stream add --config "$config"
  fi
}

# These consumers used to belong to RAILWAY_EVENTS. Remove them before
# moving their subjects into dedicated streams.
for durable in BOOKING_REQUESTS BOOKING_RESULTS BOOKING_CONFIRMATION_RESULTS; do
  if nats --server "$NATS_URL" consumer info RAILWAY_EVENTS "$durable" >/dev/null 2>&1; then
    nats --server "$NATS_URL" consumer rm RAILWAY_EVENTS "$durable" --force
  fi
done

ensure_stream RAILWAY_EVENTS /nats/streams/railway-events.json
ensure_stream RAILWAY_ORDERS_BOOKING_REQUESTED /nats/streams/railway-orders-booking-requested.json

for config in /nats/consumers/*.json; do
  durable=$(sed -n 's/.*"durable_name"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p' "$config")

  case "$config" in
    */booking-requests.json)
      stream=RAILWAY_ORDERS_BOOKING_REQUESTED
      ;;
    *)
      stream=RAILWAY_EVENTS
      ;;
  esac

  if nats --server "$NATS_URL" consumer info "$stream" "$durable" >/dev/null 2>&1; then
    nats --server "$NATS_URL" consumer edit "$stream" "$durable" --config "$config" --force
  else
    nats --server "$NATS_URL" consumer add "$stream" --config "$config"
  fi
done

echo "NATS JetStream streams and consumers are ready"
