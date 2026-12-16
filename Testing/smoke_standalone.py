import json
import sys
import urllib.error
import urllib.request

SERVICES = {
    "client-service": 8082, "tickets-service": 8083, "fleet-service": 8084,
    "schedule-service": 8085, "rating-service": 8086, "booking-service": 8087,
    "payments-service": 8088, "orders-service": 8089, "templator-service": 8090,
    "notification-service": 8091,
}

def get(url):
    with urllib.request.urlopen(url, timeout=8) as response:
        return response.status, response.headers, response.read()

failed = []
for service, port in SERVICES.items():
    for suffix in ("/actuator/health/readiness", "/v3/api-docs"):
        url = f"http://127.0.0.1:{port}{suffix}"
        try:
            status, headers, body = get(url)
            if status != 200:
                raise RuntimeError(f"HTTP {status}")
            if suffix.endswith("readiness") and json.loads(body).get("status") != "UP":
                raise RuntimeError("readiness is not UP")
            if suffix.endswith("api-docs") and "openapi" not in json.loads(body):
                raise RuntimeError("response is not an OpenAPI document")
            print(f"OK {service} {suffix}")
        except Exception as exc:
            failed.append(f"{service}{suffix}: {exc}")
try:
    status, _, _ = get("http://127.0.0.1:8099/")
    print(f"OK swagger-ui HTTP {status}")
except Exception as exc:
    failed.append(f"swagger-ui: {exc}")
if failed:
    print("\n".join(f"FAIL {item}" for item in failed), file=sys.stderr)
    raise SystemExit(1)
print("Standalone smoke test: all services and unified Swagger UI are healthy")
