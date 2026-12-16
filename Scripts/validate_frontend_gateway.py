#!/usr/bin/env python3
"""Validate the public SPA/API route contract without Docker or third-party packages."""
from __future__ import annotations

import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ROUTES = ROOT / "Docker" / "apisix" / "routes"
API_ROUTE_FILES = (
    "client-service-v1.json.template",
    "tickets-service-v1.json.template",
    "booking-service-v1.json.template",
    "rating-service-v1.json.template",
    "orders-service-v1.json.template",
    "payments-service-v1.json.template",
    "fleet-service-v1.json.template",
    "schedule-service-v1.json.template",
)
PUBLIC_REFERENCE_ROUTE_FILES = (
    "client-document-types.json",
    "client-benefit-types.json",
    "tickets-reference-data.json",
    "booking-states.json",
    "booking-change-reasons.json",
    "rating-currencies.json",
)


def load_json(path: Path) -> dict:
    with path.open(encoding="utf-8") as source:
        return json.load(source)


def main() -> None:
    static = load_json(ROUTES / "frontend-static.json")
    auth = load_json(ROUTES / "auth-frontend.json.template")

    assert static["uri"] == "/*", "Frontend must be served by the catch-all route"
    assert auth["uri"] == "/auth/*", "OIDC must have a dedicated browser route"
    assert auth["priority"] > static["priority"], "Auth route must win over SPA fallback"
    assert auth["plugins"]["openid-connect"].get("unauth_action") == "auth", (
        "Browser auth route must redirect to the identity provider"
    )
    assert auth["plugins"]["openid-connect"]["use_pkce"] is True
    assert auth["plugins"]["openid-connect"].get("force_reauthorize") is True, (
        "An explicit /auth/login navigation must start a fresh OIDC authorization flow"
    )
    assert auth["plugins"]["openid-connect"].get("authorization_params", {}).get("prompt") == "login", (
        "The login navigation must display the identity-provider login flow"
    )
    assert set(auth["plugins"]["openid-connect"]["scope"].split()) >= {"openid", "email", "profile"}
    assert auth["plugins"]["openid-connect"]["set_access_token_header"] is False, (
        "Static frontend upstream must not receive the access token"
    )
    assert auth["plugins"]["openid-connect"]["access_token_in_authorization_header"] is False
    assert auth["plugins"]["openid-connect"]["set_id_token_header"] is False
    assert auth["plugins"]["openid-connect"]["set_userinfo_header"] is False
    assert auth["plugins"]["proxy-rewrite"]["headers"]["remove"] == ["Cookie", "Authorization"]
    assert static["plugins"]["proxy-rewrite"]["headers"]["remove"] == ["Cookie", "Authorization"]

    realm = load_json(ROOT / "Docker" / "Keycloak" / "realm" / "railbooking-realm.json")
    base_user_group = next((group for group in realm.get("groups", []) if group.get("name") == "rb:base_user"), None)
    assert base_user_group is not None, "Keycloak realm must contain rb:base_user"
    assert "/rb:base_user" in realm.get("defaultGroups", []), (
        "rb:base_user must be assigned to users during Keycloak registration"
    )
    assert set(base_user_group.get("realmRoles", [])) >= {
        "rb:clientsSrv:baseUse",
        "rb:ticketsSrv:baseUse",
        "rb:bookingSrv:baseUse",
        "rb:ratingSrv:baseUse",
        "rb:ordersSrv:baseUse",
        "rb:paymentsSrv:baseUse",
    }
    apisix_client = next((client for client in realm.get("clients", []) if client.get("clientId") == "apisix"), None)
    assert apisix_client is not None, "Keycloak realm must contain the APISIX OIDC client"
    assert "http://localhost:9080/*" in apisix_client.get("redirectUris", []), (
        "Keycloak must allow the APISIX /auth/oidc/callback redirect URI"
    )
    assert auth["plugins"]["openid-connect"]["redirect_uri"] in apisix_client["redirectUris"][0] or any(
        uri.endswith("/*") and auth["plugins"]["openid-connect"]["redirect_uri"].startswith(uri[:-1])
        for uri in apisix_client["redirectUris"]
    ), "OIDC callback must match a registered Keycloak redirect URI"

    api_priorities = []
    for filename in API_ROUTE_FILES:
        route = load_json(ROUTES / filename)
        plugin = route.get("plugins", {}).get("openid-connect")
        assert plugin is not None, f"{filename}: missing OIDC authentication"
        assert plugin.get("unauth_action") == "deny", (
            f"{filename}: API requests must return 401 instead of redirecting fetch to Keycloak"
        )
        assert route["priority"] > static["priority"], (
            f"{filename}: API route must win over SPA fallback"
        )
        assert route["plugins"]["proxy-rewrite"]["headers"]["remove"] == ["Cookie"], (
            f"{filename}: remove the browser session cookie upstream but preserve the APISIX-generated Authorization token"
        )
        api_priorities.append(route["priority"])

    for filename in PUBLIC_REFERENCE_ROUTE_FILES:
        route = load_json(ROUTES / filename)
        assert "openid-connect" not in route.get("plugins", {}), (
            f"{filename}: public reference data must not require login"
        )
        assert route["priority"] > max(api_priorities), (
            f"{filename}: exact public reference route must win over protected route"
        )

    frontend_api = (ROOT / "Frontend" / "src" / "api.ts").read_text(encoding="utf-8")
    assert 'redirect: "manual"' in frontend_api, "fetch must not follow OIDC redirects"
    assert 'response.type === "opaqueredirect" || response.status === 401' in frontend_api, (
        "Unauthenticated responses and opaque redirects must be detected"
    )
    assert 'railbooking:unauthorized' in frontend_api, "401 responses must notify the SPA"
    frontend_app = (ROOT / "Frontend" / "src" / "App.tsx").read_text(encoding="utf-8")
    assert 'window.addEventListener("railbooking:unauthorized"' in frontend_app, (
        "The SPA must clear user-specific state when the APISIX session expires"
    )
    assert '"/api/v1/' in frontend_api, "SPA API calls must be same-origin"
    frontend_css = (ROOT / "Frontend" / "src" / "index.css").read_text(encoding="utf-8")
    assert "fonts.googleapis.com" not in frontend_css, "SPA styles must not depend on an external font CDN"

    print("Frontend/APISIX authentication contract: OK")
    print(
        f"Validated {len(API_ROUTE_FILES)} protected API routes, "
        f"{len(PUBLIC_REFERENCE_ROUTE_FILES)} public reference routes, auth route and SPA fallback"
    )


if __name__ == "__main__":
    main()
