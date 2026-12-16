# Frontend / APISIX smoke test (local Docker Compose)

This checklist is for the first manual run of the React SPA through APISIX. It does not replace the backend integration test suite.

## 0. Protect your local environment

- Keep your existing `.env` if it already contains working local credentials.
- If `.env` is missing, copy `.env.example` to `.env` and replace **all** `CHANGE_ME_*` values with local development secrets. Do not commit or share `.env`.
- Do not run `docker compose down -v`: it deletes local database and infrastructure volumes.

## 1. Validate and start

From the repository root:

```bash
docker compose config
docker compose up --build -d
```

Wait for health checks and inspect startup failures:

```bash
docker compose ps
docker compose logs --tail=200 frontend apisix apisix-bootstrap keycloak tomcat
```

Open **http://localhost:9080**. The frontend container is internal-only; the browser should use APISIX, not a direct Tomcat or Nginx port.

## 2. Static frontend and gateway

- `/` returns the SPA shell.
- Reloading the page at `/` works (Nginx SPA fallback).
- Browser DevTools → Network: API calls use same-origin `/api/v1/...` URLs.
- No request is sent directly to Tomcat, a service container, or Keycloak token endpoint from React code.
- `/auth/login` starts a full-page Keycloak login; `/auth/logout` ends the APISIX OIDC session.

## 3. Authentication and authorization

- In a private/incognito browser window, opening `/` shows the public SPA shell and a login action.
- Clicking **Войти** redirects to Keycloak. Sign in with the configured development test user.
- After callback, the SPA loads the client profile and protected data.
- A protected API request without a session returns `401`; the UI offers login.
- A backend `403` is shown as an access error, not treated as logout.
- Stop/restart Keycloak or expire the APISIX session only in a disposable test session; verify the UI returns to the guest/login state after `401`.

## 4. Profile and passengers

- Open profile and verify the current phone.
- Update the phone and reload to confirm persistence.
- Create a passenger with each document type exposed by the reference endpoint.
- Confirm the document form fields/required constraints follow the returned JSON Schema.
- Edit passenger and document; delete a disposable passenger.
- Verify validation errors are shown next to the form/action and do not clear unrelated fields.

## 5. Ticket availability and cart

Select departure and arrival stations and a departure date. The demo route is Moscow to Saint Petersburg on the day after the first migration; see `CATALOGS.md` to publish additional trips.

- Search for a direct journey and select seats. Check the Routes tab too.
- Check availability; confirm unavailable/locked/unknown records cannot be added as if free.
- Calculate the price and verify currency/total.
- Select a passenger and add a ticket to the cart.
- Remove a cart item and reload to confirm the cart state.

## 6. Order, Saga and payment simulator

Only use disposable local test data. The payment simulator is enabled in the Compose environment.

- Create an order from cart items.
- Verify duplicate submit does not create duplicate orders (idempotency key).
- Refresh the order list and inspect order/fulfillment states while Saga runs.
- When a payment session appears, inspect amount, currency, expiry and status.
- Run a `SUCCESS` attempt and verify the order/payment/booking reach their successful states.
- In a separate disposable order, run a `FAILURE` attempt and inspect the failure/compensation state.
- Confirm the order list only contains orders belonging to the logged-in user.

## 7. Known functional boundaries

The current API does not provide station/date train search, a public timetable, a route catalogue, carriage seat-map selection, order cancellation/refunds, or a real payment provider. The UI intentionally marks timetable/routes as future sections and uses existing trip/carriage identifiers for ticket lookup. The payment action is a local simulator, not a real charge.

## 8. Backend regression suite

Run the project's existing integration tests separately. The frontend smoke test is not a substitute for the integration suite. Do not change database schema or delete volumes as part of this UI test.
