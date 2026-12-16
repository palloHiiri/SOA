#!/bin/sh
set -eu

CONSUL_URL="${CONSUL_URL:-http://consul:8500}"
SERVICE_ID="haproxy:${HOSTNAME:-local}"
SERVICE_ADDRESS="$(hostname -i | awk '{print $1}')"

until curl --fail --silent --show-error -X PUT "${CONSUL_URL}/v1/agent/service/register" \
    -H 'Content-Type: application/json' \
    --data "{\"ID\":\"${SERVICE_ID}\",\"Name\":\"haproxy\",\"Tags\":[\"standalone\",\"haproxy\"],\"Address\":\"${SERVICE_ADDRESS}\",\"Port\":8080,\"Check\":{\"HTTP\":\"http://${SERVICE_ADDRESS}:8080/health\",\"Interval\":\"5s\",\"Timeout\":\"2s\",\"DeregisterCriticalServiceAfter\":\"1m\"}}"; do
    echo "Waiting for Consul to register haproxy"
    sleep 2
done

echo "Registered haproxy at ${SERVICE_ADDRESS}:8080 in Consul"

haproxy -W -db -f /usr/local/etc/haproxy/haproxy.cfg &
HAPROXY_PID="$!"

shutdown() {
    kill -TERM "$HAPROXY_PID" 2>/dev/null || true
    curl --silent --show-error -X PUT "${CONSUL_URL}/v1/agent/service/deregister/${SERVICE_ID}" >/dev/null || true
    wait "$HAPROXY_PID" || true
}
trap shutdown TERM INT
wait "$HAPROXY_PID"
