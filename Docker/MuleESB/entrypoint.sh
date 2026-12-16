#!/bin/sh
set -eu

CONSUL_URL="${CONSUL_URL:-http://consul:8500}"
SERVICE_NAME="tickets-service"
SERVICE_ID="${SERVICE_NAME}:${HOSTNAME:-mule}"
SERVICE_ADDRESS="$(hostname -i | awk '{print $1}')"
MULE_PID=""

shutdown() {
    if [ -n "$MULE_PID" ]; then
        kill -TERM "$MULE_PID" 2>/dev/null || true
        wait "$MULE_PID" 2>/dev/null || true
    fi
    curl --silent --show-error -X PUT "$CONSUL_URL/v1/agent/service/deregister/$SERVICE_ID" >/dev/null 2>&1 || true
}

trap shutdown INT TERM EXIT

/opt/mule/bin/mule &
MULE_PID="$!"

until curl -fsS http://127.0.0.1:8081/health >/dev/null 2>&1; do
    if ! kill -0 "$MULE_PID" 2>/dev/null; then
        echo "Mule runtime stopped before becoming healthy" >&2
        wait "$MULE_PID"
        exit 1
    fi
    sleep 3
done

until curl --fail --silent --show-error -X PUT "$CONSUL_URL/v1/agent/service/register" \
    -H 'Content-Type: application/json' \
    --data "{\"ID\":\"$SERVICE_ID\",\"Name\":\"$SERVICE_NAME\",\"Tags\":[\"mule-esb\",\"rest-adapter\"],\"Address\":\"$SERVICE_ADDRESS\",\"Port\":8081,\"Check\":{\"HTTP\":\"http://$SERVICE_ADDRESS:8081/health\",\"Interval\":\"5s\",\"Timeout\":\"2s\",\"DeregisterCriticalServiceAfter\":\"1m\"}}" >/dev/null; do
    echo "Waiting for Consul to register Mule ESB"
    sleep 3
done

echo "Registered Mule REST adapter at $SERVICE_ADDRESS:8081 as $SERVICE_NAME"
wait "$MULE_PID"
