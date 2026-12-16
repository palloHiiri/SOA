import json
import os
import time
import urllib.error
import urllib.parse
import urllib.request

BASE_URL = os.environ.get("KEYCLOAK_URL", "http://keycloak:8080").rstrip("/")
ADMIN = os.environ["KEYCLOAK_ADMIN"]
PASSWORD = os.environ["KEYCLOAK_ADMIN_PASSWORD"]
APISIX_URL = os.environ["APISIX_PUBLIC_URL"].rstrip("/")


def request(method, path, token=None, data=None):
    body = None if data is None else json.dumps(data).encode()
    headers = {"Accept": "application/json"}
    if body is not None:
        headers["Content-Type"] = "application/json"
    if token:
        headers["Authorization"] = f"Bearer {token}"
    req = urllib.request.Request(BASE_URL + path, data=body, headers=headers, method=method)
    with urllib.request.urlopen(req, timeout=15) as response:
        raw = response.read()
        return json.loads(raw) if raw else None


def get_admin_token():
    payload = urllib.parse.urlencode({
        "grant_type": "password",
        "client_id": "admin-cli",
        "username": ADMIN,
        "password": PASSWORD,
    }).encode()
    req = urllib.request.Request(
        f"{BASE_URL}/realms/master/protocol/openid-connect/token",
        data=payload,
        headers={"Content-Type": "application/x-www-form-urlencoded", "Accept": "application/json"},
        method="POST",
    )
    with urllib.request.urlopen(req, timeout=15) as response:
        return json.loads(response.read())["access_token"]


def main():
    token = None
    last_error = None
    for attempt in range(1, 91):
        try:
            token = get_admin_token()
            break
        except Exception as exc:
            last_error = exc
            if attempt % 6 == 0:
                print(f"Waiting for Keycloak admin API ({attempt}/90): {exc}", flush=True)
            time.sleep(4)
    if not token:
        raise RuntimeError(f"Could not authenticate to Keycloak admin API: {last_error}")

    for realm_name in ("master", "railbooking"):
        realm = request("GET", f"/admin/realms/{realm_name}", token)
        realm["sslRequired"] = "none"
        request("PUT", f"/admin/realms/{realm_name}", token, realm)
        verified = request("GET", f"/admin/realms/{realm_name}", token)
        if verified.get("sslRequired") != "none":
            raise RuntimeError(f"Realm {realm_name} still requires SSL: {verified.get('sslRequired')}")
        print(f"Realm {realm_name}: sslRequired=none", flush=True)

    clients = request(
        "GET",
        "/admin/realms/railbooking/clients?" + urllib.parse.urlencode({"clientId": "apisix"}),
        token,
    )
    if not clients:
        raise RuntimeError("Keycloak client 'apisix' was not found in realm 'railbooking'")

    client = clients[0]
    client["redirectUris"] = [
        f"{APISIX_URL}/auth/oidc/callback",
        f"{APISIX_URL}/*",
    ]
    client["webOrigins"] = [APISIX_URL]
    attributes = client.get("attributes") or {}
    attributes["post.logout.redirect.uris"] = f"{APISIX_URL}/*"
    client["attributes"] = attributes
    request("PUT", f"/admin/realms/railbooking/clients/{client['id']}", token, client)

    verified = request("GET", f"/admin/realms/railbooking/clients/{client['id']}", token)
    expected_callback = f"{APISIX_URL}/auth/oidc/callback"
    if expected_callback not in (verified.get("redirectUris") or []):
        raise RuntimeError(f"APISIX callback URI was not saved: {verified.get('redirectUris')}")
    if APISIX_URL not in (verified.get("webOrigins") or []):
        raise RuntimeError(f"APISIX web origin was not saved: {verified.get('webOrigins')}")

    print(f"APPLIED AND VERIFIED: master/railbooking sslRequired=none", flush=True)
    print(f"APPLIED AND VERIFIED: apisix redirect URI={expected_callback}", flush=True)
    print(f"APPLIED AND VERIFIED: apisix wildcard={APISIX_URL}/*; webOrigin={APISIX_URL}", flush=True)


if __name__ == "__main__":
    main()
