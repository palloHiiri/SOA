import asyncio
import hashlib
import json
import os
import time
import uuid
from contextlib import contextmanager
from datetime import date, datetime, timedelta, timezone

import nats
from nats.js.api import ConsumerConfig, DeliverPolicy
import psycopg
from psycopg import sql
import pytest
import requests

KEYCLOAK = os.environ["KEYCLOAK_URL"]
TOMCAT = os.environ["TOMCAT_URL"]
NATS = os.environ["NATS_URL"]
CLIENT = f"{TOMCAT}/client-service-v1.0.0"
TICKETS = f"{TOMCAT}/ticket-service-v1.0.0"
BOOKING = f"{TOMCAT}/booking-service-v1.0.0"
RATING = f"{TOMCAT}/rating-service-v1.0.0"
PAYMENTS = f"{TOMCAT}/payments-service-v1.0.0"
ORDERS = f"{TOMCAT}/orders-service-v1.0.0"
CONDUCTOR = os.getenv("CONDUCTOR_URL", "http://conductor:8080")
MAILPIT_API = os.getenv("MAILPIT_API_URL", "http://mailpit:8025")
REALM = "railbooking"
CLI_CLIENT = "railbooking-cli"
TEST_TICKETS = [
    "10000000-0000-4000-8000-000000000001",
    "10000000-0000-4000-8000-000000000002",
    "10000000-0000-4000-8000-000000000003",
    "10000000-0000-4000-8000-000000000004",
    "10000000-0000-4000-8000-000000000005",
]
UNMAPPED_TEST_TICKET = "10000000-0000-4000-8000-000000000006"


def keycloak_token(data, realm=REALM):
    last_error = None
    for attempt in range(3):
        try:
            response = requests.post(
                f"{KEYCLOAK}/realms/{realm}/protocol/openid-connect/token",
                data=data, timeout=(5, 30),
            )
            if response.status_code < 500:
                return response
            last_error = f"HTTP {response.status_code}: {response.text}"
        except requests.RequestException as exception:
            last_error = str(exception)
        if attempt < 2:
            time.sleep(1)
    raise AssertionError(f"Keycloak token endpoint did not respond after 3 attempts: {last_error}")


def login(username=None, password=None):
    response = keycloak_token({
        "grant_type": "password",
        "client_id": CLI_CLIENT,
        "client_secret": os.environ["KEYCLOAK_CLI_SECRET"],
        "username": username or os.environ["TEST_USER_USERNAME"],
        "password": password or os.environ["TEST_USER_PASSWORD"],
    })
    assert response.status_code == 200, (
        f"Keycloak token request failed ({response.status_code}): {response.text}"
    )
    return response.json()["access_token"]


def bearer(value):
    return {"Authorization": f"Bearer {value}"}


def service_token(client_id, client_secret):
    response = keycloak_token({
        "grant_type": "client_credentials", "client_id": client_id, "client_secret": client_secret,
    })
    assert response.status_code == 200, response.text
    return response.json()["access_token"]


def jwt_claim(headers, claim):
    import base64

    token = headers["Authorization"].split()[1]
    payload = token.split(".")[1]
    payload += "=" * (-len(payload) % 4)
    return json.loads(base64.urlsafe_b64decode(payload)).get(claim)


def jwt_subject(headers):
    return jwt_claim(headers, "sub")


@pytest.fixture
def auth():
    return bearer(login())


def admin_token():
    response = keycloak_token({
        "grant_type": "password",
        "client_id": "admin-cli",
        "username": os.environ["KEYCLOAK_ADMIN_USERNAME"],
        "password": os.environ["KEYCLOAK_ADMIN_PASSWORD"],
    }, realm="master")
    assert response.status_code == 200, (
        f"Keycloak admin token request failed ({response.status_code}): {response.text}"
    )
    return response.json()["access_token"]


@contextmanager
def temporary_user(roles=()):
    admin = bearer(admin_token())
    username = f"integration-{uuid.uuid4().hex[:12]}"
    password = f"T-{uuid.uuid4().hex}-9a!"
    created = requests.post(
        f"{KEYCLOAK}/admin/realms/{REALM}/users",
        headers=admin,
        json={
            "username": username,
            "enabled": True,
            "email": f"{username}@integration.test",
            "emailVerified": True,
            "firstName": "Integration",
            "lastName": "Test",
            "requiredActions": [],
            "credentials": [{"type": "password", "value": password, "temporary": False}],
        },
        timeout=20,
    )
    assert created.status_code == 201, created.text
    location = created.headers["Location"]
    user_id = location.rstrip("/").split("/")[-1]
    try:
        memberships = requests.get(
            f"{KEYCLOAK}/admin/realms/{REALM}/users/{user_id}/groups",
            headers=admin,
            timeout=20,
        )
        assert memberships.status_code == 200, memberships.text
        for group in memberships.json():
            if group.get("name") == "rb:base_user":
                removed = requests.delete(
                    f"{KEYCLOAK}/admin/realms/{REALM}/users/{user_id}/groups/{group['id']}",
                    headers=admin,
                    timeout=20,
                )
                assert removed.status_code == 204, removed.text
        for role_name in roles:
            role_response = requests.get(
                f"{KEYCLOAK}/admin/realms/{REALM}/roles/{role_name}", headers=admin, timeout=20
            )
            assert role_response.status_code == 200, role_response.text
            mapped = requests.post(
                f"{KEYCLOAK}/admin/realms/{REALM}/users/{user_id}/role-mappings/realm",
                headers=admin, json=[role_response.json()], timeout=20,
            )
            assert mapped.status_code == 204, mapped.text
        yield {"username": username, "password": password, "headers": bearer(login(username, password))}
    finally:
        deleted = requests.delete(
            f"{KEYCLOAK}/admin/realms/{REALM}/users/{user_id}", headers=admin, timeout=20
        )
        assert deleted.status_code == 204, deleted.text


@pytest.fixture(scope="session")
def booking_db_config():
    return {
        "host": os.getenv("POSTGRES_HOST", "postgres"),
        "port": int(os.getenv("POSTGRES_PORT", "5432")),
        "dbname": "bookingdb",
        "user": os.environ["BOOKING_DB_USER"],
        "password": os.environ["BOOKING_DB_PASSWORD"],
    }


@pytest.fixture(scope="session")
def booking_migrator_db_config():
    return {
        "host": os.getenv("POSTGRES_HOST", "postgres"),
        "port": int(os.getenv("POSTGRES_PORT", "5432")),
        "dbname": "bookingdb",
        "user": os.environ["BOOKING_DB_MIGRATOR_USER"],
        "password": os.environ["BOOKING_DB_MIGRATOR_PASSWORD"],
    }


@pytest.fixture(scope="session")
def rating_db_config():
    return {
        "host": os.getenv("POSTGRES_HOST", "postgres"),
        "port": int(os.getenv("POSTGRES_PORT", "5432")),
        "dbname": "ratingdb",
        "user": os.environ["RATING_DB_USER"],
        "password": os.environ["RATING_DB_PASSWORD"],
    }


@pytest.fixture(scope="session")
def rating_migrator_db_config():
    return {
        "host": os.getenv("POSTGRES_HOST", "postgres"),
        "port": int(os.getenv("POSTGRES_PORT", "5432")),
        "dbname": "ratingdb",
        "user": os.environ["RATING_DB_MIGRATOR_USER"],
        "password": os.environ["RATING_DB_MIGRATOR_PASSWORD"],
    }


@pytest.fixture(scope="session")
def payments_db_config():
    return {
        "host": os.getenv("POSTGRES_HOST", "postgres"),
        "port": int(os.getenv("POSTGRES_PORT", "5432")),
        "dbname": "paymentsdb",
        "user": os.environ["PAYMENTS_DB_USER"],
        "password": os.environ["PAYMENTS_DB_PASSWORD"],
    }


@pytest.fixture(scope="session")
def payments_migrator_db_config():
    return {
        "host": os.getenv("POSTGRES_HOST", "postgres"),
        "port": int(os.getenv("POSTGRES_PORT", "5432")),
        "dbname": "paymentsdb",
        "user": os.environ["PAYMENTS_DB_MIGRATOR_USER"],
        "password": os.environ["PAYMENTS_DB_MIGRATOR_PASSWORD"],
    }


@pytest.fixture(scope="session")
def orders_db_config():
    return {
        "host": os.getenv("POSTGRES_HOST", "postgres"),
        "port": int(os.getenv("POSTGRES_PORT", "5432")),
        "dbname": "ordersdb",
        "user": os.environ["ORDERS_DB_USER"],
        "password": os.environ["ORDERS_DB_PASSWORD"],
    }


@pytest.fixture(scope="session")
def orders_migrator_db_config():
    return {
        "host": os.getenv("POSTGRES_HOST", "postgres"),
        "port": int(os.getenv("POSTGRES_PORT", "5432")),
        "dbname": "ordersdb",
        "user": os.environ["ORDERS_DB_MIGRATOR_USER"],
        "password": os.environ["ORDERS_DB_MIGRATOR_PASSWORD"],
    }


@pytest.fixture(scope="session")
def templator_db_config():
    return {
        "host": os.getenv("POSTGRES_HOST", "postgres"),
        "port": int(os.getenv("POSTGRES_PORT", "5432")),
        "dbname": "templatorsdb",
        "user": os.environ["TEMPLATOR_DB_USER"],
        "password": os.environ["TEMPLATOR_DB_PASSWORD"],
    }


@pytest.fixture(scope="session")
def notification_db_config():
    return {
        "host": os.getenv("POSTGRES_HOST", "postgres"),
        "port": int(os.getenv("POSTGRES_PORT", "5432")),
        "dbname": "notificationdb",
        "user": os.environ["NOTIFICATION_DB_USER"],
        "password": os.environ["NOTIFICATION_DB_PASSWORD"],
    }


@contextmanager
def db(booking_db_config):
    connection = psycopg.connect(**booking_db_config)
    try:
        yield connection
        connection.commit()
    finally:
        connection.close()


def passenger_payload(document_number=None, overrides=None, **fields):
    payload = {
        "firstName": "Test",
        "lastName": "Passenger",
        "hasNoPatronymic": True,
        "patronymic": None,
        "dateOfBirth": "1990-01-01",
        "benefitId": None,
        "document": {
            "documentTypeId": 1,
            "documentData": {
                "series": "1234",
                "number": document_number or str(uuid.uuid4().int % 1000000).zfill(6),
                "issuedAt": "2010-01-01",
            },
        },
    }
    payload.update(overrides or {})
    payload.update(fields)
    return payload


def create_passenger(headers, **overrides):
    response = requests.post(
        f"{CLIENT}/api/v1/clients/me/passengers", headers=headers,
        json=passenger_payload(**overrides), timeout=20,
    )
    assert response.status_code == 201, response.text
    return response.json()


def reset_fixture_tickets(booking_migrator_db_config):
    with db(booking_migrator_db_config) as connection:
        free_state_id = connection.execute(
            "select booking_status_id from booking_states where code = 'FREE'"
        ).fetchone()[0]
        connection.execute(
            "delete from booking_histories where booking_id in "
            "(select booking_id from bookings where ticket_id::text = any(%s))",
            (TEST_TICKETS,),
        )
        connection.execute(
            "update bookings set last_status_id = %s, lock_expires_at = null "
            "where ticket_id::text = any(%s)",
            (free_state_id, TEST_TICKETS),
        )


def free_tickets(headers, count=1):
    available = []
    for candidate in TEST_TICKETS:
        response = requests.post(
            f"{BOOKING}/api/v1/bookings/availability-checks", headers=headers,
            json={"ticketId": candidate}, timeout=20,
        )
        assert response.status_code == 200, response.text
        if response.json()["exists"] and response.json()["available"]:
            available.append(candidate)
            if len(available) == count:
                return available
    return available


def availability(headers, ticket_id):
    response = requests.post(
        f"{BOOKING}/api/v1/bookings/availability-checks", headers=headers,
        json={"ticketId": ticket_id}, timeout=20,
    )
    assert response.status_code == 200, response.text
    return response.json()



def test_orders_service_is_deployed():
    response = requests.get(
        f"{ORDERS}/actuator/health/readiness", timeout=10
    )
    assert response.status_code == 200 and response.json().get("status") == "UP", (
        "Orders WAR is not deployed or did not start in Tomcat. Rebuild and recreate "
        "the Tomcat container with `docker compose build --no-cache tomcat && "
        "docker compose up -d --force-recreate tomcat`, then inspect "
        "`docker compose logs --tail=300 tomcat` if readiness still fails. "
        f"Received HTTP {response.status_code}: {response.text[:500]}"
    )


def test_clients_profile_and_reference_api(auth):
    created = requests.post(f"{CLIENT}/api/v1/clients/me", headers=auth, timeout=20)
    assert created.status_code in (201, 409), created.text
    assert requests.get(f"{CLIENT}/api/v1/clients/me", headers=auth, timeout=20).status_code == 200

    updated = requests.patch(
        f"{CLIENT}/api/v1/clients/me", headers=auth,
        json={"phone": "+4915112345678"}, timeout=20,
    )
    assert updated.status_code == 200, updated.text
    assert updated.json()["phone"] == "+4915112345678"
    assert requests.patch(
        f"{CLIENT}/api/v1/clients/me", headers=auth,
        json={"phone": "not-a-phone"}, timeout=20,
    ).status_code == 400
    assert requests.patch(
        f"{CLIENT}/api/v1/clients/me", headers={**auth, "Content-Type": "application/json"},
        data="{broken-json", timeout=20,
    ).status_code == 400
    document_types = requests.get(f"{CLIENT}/api/v1/document-types", timeout=20)
    assert document_types.status_code == 200, document_types.text
    passport = next((item for item in document_types.json() if item["code"] == "RU_PASSPORT"), None)
    assert passport is not None
    assert passport["schema"]["type"] == "object"
    assert {"series", "number", "issuedAt"}.issubset(passport["schema"]["properties"])
    assert requests.get(f"{CLIENT}/api/v1/benefit-types", timeout=20).status_code == 200
    assert requests.get(f"{CLIENT}/api/v1/document-types", headers=auth, timeout=20).status_code == 200


def test_clients_passenger_document_benefit_and_validation(auth):
    profile = requests.post(f"{CLIENT}/api/v1/clients/me", headers=auth, timeout=20)
    assert profile.status_code in (201, 409), profile.text

    invalid = requests.post(
        f"{CLIENT}/api/v1/clients/me/passengers", headers=auth,
        json=passenger_payload(overrides={"dateOfBirth": (date.today() + timedelta(days=1)).isoformat()}),
        timeout=20,
    )
    assert invalid.status_code == 400, invalid.text

    invalid_patronymic = requests.post(
        f"{CLIENT}/api/v1/clients/me/passengers", headers=auth,
        json=passenger_payload(overrides={"hasNoPatronymic": False, "patronymic": None}), timeout=20,
    )
    assert invalid_patronymic.status_code == 400, invalid_patronymic.text

    invalid_schema = requests.post(
        f"{CLIENT}/api/v1/clients/me/passengers", headers=auth,
        json=passenger_payload(overrides={"document": {"documentTypeId": 1, "documentData": {"series": "bad"}}}),
        timeout=20,
    )
    assert invalid_schema.status_code == 400, invalid_schema.text

    invalid_type = requests.post(
        f"{CLIENT}/api/v1/clients/me/passengers", headers=auth,
        json=passenger_payload(overrides={"document": {"documentTypeId": 999999, "documentData": {}}}),
        timeout=20,
    )
    assert invalid_type.status_code == 400, invalid_type.text

    passenger = create_passenger(auth)
    passenger_id = passenger["id"]
    url = f"{CLIENT}/api/v1/clients/me/passengers/{passenger_id}"
    document_url = f"{url}/document"
    try:
        listed = requests.get(f"{CLIENT}/api/v1/clients/me/passengers", headers=auth, timeout=20)
        assert listed.status_code == 200 and any(item["id"] == passenger_id for item in listed.json())
        assert requests.get(url, headers=auth, timeout=20).status_code == 200
        assert requests.patch(url, headers=auth, json={"lastName": "Updated"}, timeout=20).json()["lastName"] == "Updated"

        with_benefit = requests.patch(url, headers=auth, json={"benefitId": 1}, timeout=20)
        assert with_benefit.status_code == 200, with_benefit.text
        assert with_benefit.json()["benefitId"] == 1
        cleared = requests.patch(url, headers=auth, json={"clearBenefit": True}, timeout=20)
        assert cleared.status_code == 200 and cleared.json()["benefitId"] is None
        assert requests.patch(url, headers=auth, json={"benefitId": 999999}, timeout=20).status_code == 400
        assert requests.patch(url, headers=auth, json={"benefitId": 1, "clearBenefit": True}, timeout=20).status_code == 400
        assert requests.patch(url, headers=auth, json={"dateOfBirth": (date.today() + timedelta(days=1)).isoformat()}, timeout=20).status_code == 400
        assert requests.patch(url, headers=auth, json={"hasNoPatronymic": True, "patronymic": "ShouldFail"}, timeout=20).status_code == 400

        first_document = requests.get(document_url, headers=auth, timeout=20)
        assert first_document.status_code == 200, first_document.text
        replacement = {
            "documentTypeId": 1,
            "documentData": {"series": "4321", "number": str(uuid.uuid4().int % 1000000).zfill(6), "issuedAt": "2015-02-03"},
        }
        replaced = requests.put(document_url, headers=auth, json=replacement, timeout=20)
        assert replaced.status_code == 200, replaced.text
        assert replaced.json()["documentData"]["series"] == "4321"
        assert requests.put(document_url, headers=auth, json={"documentTypeId": 1, "documentData": {"series": "x"}}, timeout=20).status_code == 400
        assert requests.put(document_url, headers=auth, json={"documentTypeId": 999999, "documentData": {}}, timeout=20).status_code == 400
    finally:
        deleted = requests.delete(url, headers=auth, timeout=20)
        assert deleted.status_code == 204, deleted.text
    assert requests.get(url, headers=auth, timeout=20).status_code == 404
    assert requests.get(document_url, headers=auth, timeout=20).status_code == 404
    assert requests.get(f"{CLIENT}/api/v1/clients/me/passengers/0", headers=auth, timeout=20).status_code == 400


def test_clients_cart_api(auth):
    profile = requests.post(f"{CLIENT}/api/v1/clients/me", headers=auth, timeout=20)
    assert profile.status_code in (201, 409), profile.text
    passenger = create_passenger(auth)
    passenger_id = passenger["id"]
    cart_url = f"{CLIENT}/api/v1/clients/me/cart"
    ticket_ids = free_tickets(auth)
    assert ticket_ids, "No free fixture ticket is available for cart test"
    item_url = f"{cart_url}/items"
    try:
        assert requests.get(cart_url, headers=auth, timeout=20).status_code == 200
        added = requests.post(item_url, headers=auth, json={"ticketId": ticket_ids[0], "passengerId": passenger_id}, timeout=20)
        assert added.status_code == 201, added.text
        item_id = added.json()["cartItemId"]
        duplicate = requests.post(
            item_url, headers=auth,
            json={"ticketId": ticket_ids[0], "passengerId": passenger_id}, timeout=20,
        )
        assert duplicate.status_code == 409, duplicate.text
        duplicate_body = duplicate.text.lower()
        assert "uq_client_cart_ticket_passenger" not in duplicate_body
        assert "duplicate key" not in duplicate_body
        assert "insert into" not in duplicate_body
        assert requests.post(item_url, headers=auth, json={"ticketId": ticket_ids[0], "passengerId": 999999999}, timeout=20).status_code == 404
        assert requests.post(item_url, headers=auth, json={"ticketId": "bad", "passengerId": passenger_id}, timeout=20).status_code == 400
        assert any(row["cartItemId"] == item_id for row in requests.get(cart_url, headers=auth, timeout=20).json())
        assert requests.delete(f"{item_url}/{item_id}", headers=auth, timeout=20).status_code == 204
        assert requests.delete(f"{item_url}/{item_id}", headers=auth, timeout=20).status_code == 404
    finally:
        requests.delete(f"{CLIENT}/api/v1/clients/me/passengers/{passenger_id}", headers=auth, timeout=20)


def test_clients_data_isolation_between_users(auth):
    profile = requests.post(f"{CLIENT}/api/v1/clients/me", headers=auth, timeout=20)
    assert profile.status_code in (201, 409), profile.text
    with temporary_user(["rb:clientsSrv:baseUse", "rb:bookingSrv:baseUse"]) as other:
        created = requests.post(f"{CLIENT}/api/v1/clients/me", headers=other["headers"], timeout=20)
        assert created.status_code in (201, 409), created.text
        passenger = create_passenger(other["headers"])
        passenger_url = f"{CLIENT}/api/v1/clients/me/passengers/{passenger['id']}"
        cart_url = f"{CLIENT}/api/v1/clients/me/cart"
        cart_item_id = None
        try:
            assert requests.get(passenger_url, headers=auth, timeout=20).status_code == 404
            assert requests.patch(passenger_url, headers=auth, json={"lastName": "Intruder"}, timeout=20).status_code == 404
            assert requests.delete(passenger_url, headers=auth, timeout=20).status_code == 404
            assert requests.get(f"{passenger_url}/document", headers=auth, timeout=20).status_code == 404
            assert requests.put(f"{passenger_url}/document", headers=auth,
                                json={"documentTypeId": 1, "documentData": {"series": "1234", "number": "123456", "issuedAt": "2010-01-01"}},
                                timeout=20).status_code == 404

            candidates = free_tickets(auth)
            if candidates:
                added = requests.post(f"{cart_url}/items", headers=other["headers"],
                                      json={"ticketId": candidates[0], "passengerId": passenger["id"]}, timeout=20)
                assert added.status_code == 201, added.text
                cart_item_id = added.json()["cartItemId"]
                assert all(item["cartItemId"] != cart_item_id for item in requests.get(cart_url, headers=auth, timeout=20).json())
                assert requests.delete(f"{cart_url}/items/{cart_item_id}", headers=auth, timeout=20).status_code == 404
                assert requests.delete(f"{cart_url}/items/{cart_item_id}", headers=other["headers"], timeout=20).status_code == 204
        finally:
            assert requests.delete(passenger_url, headers=other["headers"], timeout=20).status_code == 204



def test_tickets_all_endpoints_and_validation(auth):
    assert requests.get(f"{TICKETS}/api/v1/tickets/ticket-types", timeout=20).status_code == 200
    assert requests.get(f"{TICKETS}/api/v1/tickets/ticket-types", headers=auth, timeout=20).status_code == 200
    ticket = requests.get(f"{TICKETS}/api/v1/tickets/{TEST_TICKETS[0]}", headers=auth, timeout=20)
    assert ticket.status_code == 200, ticket.text
    assert requests.get(f"{TICKETS}/api/v1/tickets/{uuid.uuid4()}", headers=auth, timeout=20).status_code == 404
    assert requests.get(f"{TICKETS}/api/v1/tickets/not-a-uuid", headers=auth, timeout=20).status_code == 400

    carriage = requests.get(f"{TICKETS}/api/v1/tickets", params={"tripId": 1001, "carriageId": 25}, headers=auth, timeout=20)
    assert carriage.status_code == 200 and len(carriage.json()) >= 3
    seat = requests.get(f"{TICKETS}/api/v1/tickets", params={"tripId": 1001, "carriageId": 25, "carriageSeatId": 2}, headers=auth, timeout=20)
    assert seat.status_code == 200 and seat.json()["ticketId"] == TEST_TICKETS[1]
    assert requests.get(f"{TICKETS}/api/v1/tickets", params={"tripId": 1001, "carriageId": 25, "carriageSeatId": 999}, headers=auth, timeout=20).status_code == 404
    assert requests.get(f"{TICKETS}/api/v1/tickets", params={"tripId": -1, "carriageId": 25}, headers=auth, timeout=20).status_code == 400
    assert requests.get(f"{TICKETS}/api/v1/tickets", params={"tripId": 1001, "carriageId": 25, "carriageSeatId": 0}, headers=auth, timeout=20).status_code == 400
    assert requests.get(f"{TICKETS}/api/v1/tickets", params={"tripId": 1001}, headers=auth, timeout=20).status_code == 400
    empty = requests.get(f"{TICKETS}/api/v1/tickets", params={"tripId": 999999, "carriageId": 999999}, headers=auth, timeout=20)
    assert empty.status_code == 200 and empty.json() == []

    batch = requests.post(f"{TICKETS}/api/v1/tickets/batch-check", headers=auth, json={"ticketIds": TEST_TICKETS[:3]}, timeout=20)
    assert batch.status_code == 200 and set(batch.json()["existingTicketIds"]) == set(TEST_TICKETS[:3])
    unknown = str(uuid.uuid4())
    missing = requests.post(f"{TICKETS}/api/v1/tickets/batch-check", headers=auth, json={"ticketIds": [unknown]}, timeout=20)
    assert missing.status_code == 200 and missing.json()["existingTicketIds"] == []
    assert requests.post(f"{TICKETS}/api/v1/tickets/batch-check", headers=auth, json={"ticketIds": []}, timeout=20).status_code == 400
    assert requests.post(f"{TICKETS}/api/v1/tickets/batch-check", headers=auth, json={"ticketIds": [None]}, timeout=20).status_code == 400
    boundary_ids = TEST_TICKETS + [str(uuid.uuid4()) for _ in range(195)]
    boundary = requests.post(f"{TICKETS}/api/v1/tickets/batch-check", headers=auth, json={"ticketIds": boundary_ids}, timeout=20)
    assert boundary.status_code == 200 and set(boundary.json()["existingTicketIds"]) == set(TEST_TICKETS)
    assert requests.post(f"{TICKETS}/api/v1/tickets/batch-check", headers=auth, json={"ticketIds": [TEST_TICKETS[0], TEST_TICKETS[0]]}, timeout=20).status_code == 400
    assert requests.post(f"{TICKETS}/api/v1/tickets/batch-check", headers=auth, json={"ticketIds": [str(uuid.uuid4()) for _ in range(201)]}, timeout=20).status_code == 400

    bulk = requests.post(
        f"{TICKETS}/api/v1/tickets/bulk", headers=auth,
        json={"ticketIds": TEST_TICKETS[:3]}, timeout=20,
    )
    assert bulk.status_code == 200, bulk.text
    assert [item["ticketId"] for item in bulk.json()["tickets"]] == TEST_TICKETS[:3]
    assert bulk.json()["tickets"][1] == {
        "ticketId": TEST_TICKETS[1], "carriageId": 25, "ticketTypeCode": "ECONOMY",
        "tripId": 1001, "carriageSeatId": 2, "ticketTypeName": "Эконом"
    }
    partial = requests.post(
        f"{TICKETS}/api/v1/tickets/bulk", headers=auth,
        json={"ticketIds": [TEST_TICKETS[0], str(uuid.uuid4())]}, timeout=20,
    )
    assert partial.status_code == 200 and len(partial.json()["tickets"]) == 1
    assert requests.post(f"{TICKETS}/api/v1/tickets/bulk", headers=auth, json={"ticketIds": []}, timeout=20).status_code == 400
    assert requests.post(f"{TICKETS}/api/v1/tickets/bulk", headers=auth, json={"ticketIds": [None]}, timeout=20).status_code == 400
    assert requests.post(f"{TICKETS}/api/v1/tickets/bulk", headers=auth, json={"ticketIds": ["not-a-uuid"]}, timeout=20).status_code == 400
    assert requests.post(
        f"{TICKETS}/api/v1/tickets/bulk", headers=auth,
        json={"ticketIds": [TEST_TICKETS[0], TEST_TICKETS[0]]}, timeout=20,
    ).status_code == 400
    assert requests.post(
        f"{TICKETS}/api/v1/tickets/bulk", headers=auth,
        json={"ticketIds": [str(uuid.uuid4()) for _ in range(101)]}, timeout=20,
    ).status_code == 400
    assert requests.post(f"{TICKETS}/api/v1/tickets/bulk", json={"ticketIds": [TEST_TICKETS[0]]}, timeout=20).status_code == 401
    with temporary_user(["rb:ratingSrv:baseUse"]) as no_ticket_role:
        assert requests.post(
            f"{TICKETS}/api/v1/tickets/bulk", headers=no_ticket_role["headers"],
            json={"ticketIds": [TEST_TICKETS[0]]}, timeout=20,
        ).status_code == 403

    assert requests.get(f"{TICKETS}/api/v1/tickets/{TEST_TICKETS[0]}", timeout=20).status_code == 401
    assert requests.post(f"{TICKETS}/api/v1/tickets/batch-check", json={"ticketIds": [TEST_TICKETS[0]]}, timeout=20).status_code == 401



def test_booking_all_endpoints_validation_and_security(auth):
    assert requests.get(f"{BOOKING}/api/v1/bookings/states", timeout=20).status_code == 200
    assert requests.get(f"{BOOKING}/api/v1/bookings/change-reasons", timeout=20).status_code == 200
    assert requests.get(f"{BOOKING}/api/v1/bookings/states", headers=auth, timeout=20).status_code == 200

    single = requests.post(f"{BOOKING}/api/v1/bookings/availability-checks", headers=auth, json={"ticketId": TEST_TICKETS[0]}, timeout=20)
    assert single.status_code == 200 and single.json()["exists"] is True
    unknown = str(uuid.uuid4())
    missing = requests.post(f"{BOOKING}/api/v1/bookings/availability-checks", headers=auth, json={"ticketId": unknown}, timeout=20)
    assert missing.status_code == 200 and missing.json() == {"ticketId": unknown, "exists": False, "bookingState": None, "available": False}

    batch = requests.post(f"{BOOKING}/api/v1/bookings/availability-checks/batch", headers=auth,
                          json={"ticketIds": TEST_TICKETS[:3] + [unknown]}, timeout=20)
    assert batch.status_code == 200 and len(batch.json()["results"]) == 4
    assert batch.json()["results"][-1]["exists"] is False
    assert requests.post(f"{BOOKING}/api/v1/bookings/availability-checks/batch", headers=auth, json={"ticketIds": []}, timeout=20).status_code == 400
    assert requests.post(f"{BOOKING}/api/v1/bookings/availability-checks/batch", headers=auth, json={"ticketIds": [TEST_TICKETS[0], TEST_TICKETS[0]]}, timeout=20).status_code == 400
    assert requests.post(f"{BOOKING}/api/v1/bookings/availability-checks/batch", headers=auth, json={"ticketIds": [None]}, timeout=20).status_code == 400
    boundary_ids = TEST_TICKETS + [str(uuid.uuid4()) for _ in range(195)]
    boundary = requests.post(f"{BOOKING}/api/v1/bookings/availability-checks/batch", headers=auth, json={"ticketIds": boundary_ids}, timeout=20)
    assert boundary.status_code == 200 and len(boundary.json()["results"]) == 200
    assert requests.post(f"{BOOKING}/api/v1/bookings/availability-checks/batch", headers=auth,
                         json={"ticketIds": [str(uuid.uuid4()) for _ in range(201)]}, timeout=20).status_code == 400
    assert requests.post(f"{BOOKING}/api/v1/bookings/availability-checks", headers=auth, json={"ticketId": "bad"}, timeout=20).status_code == 400
    assert requests.post(
        f"{BOOKING}/api/v1/bookings/availability-checks", headers={**auth, "Content-Type": "application/json"},
        data="{broken-json", timeout=20,
    ).status_code == 400

    carriage = requests.get(f"{BOOKING}/api/v1/bookings/availability-checks", params={"tripId": 1001, "carriageId": 25}, headers=auth, timeout=20)
    assert carriage.status_code == 200 and len(carriage.json()["results"]) >= 3
    assert requests.get(f"{BOOKING}/api/v1/bookings/availability-checks", params={"tripId": -1, "carriageId": 25}, headers=auth, timeout=20).status_code == 400
    assert requests.get(f"{BOOKING}/api/v1/bookings/availability-checks", params={"tripId": 1001}, headers=auth, timeout=20).status_code == 400

    assert requests.post(f"{BOOKING}/api/v1/bookings/availability-checks", json={"ticketId": TEST_TICKETS[0]}, timeout=20).status_code == 401


def test_clients_checkout_context_clear_restore_and_internal_key(auth):
    profile = requests.post(f"{CLIENT}/api/v1/clients/me", headers=auth, timeout=20)
    assert profile.status_code in (201, 409), profile.text
    client_id = requests.get(f"{CLIENT}/api/v1/clients/me", headers=auth, timeout=20).json()["id"]
    passenger = create_passenger(auth)
    ticket_ids = free_tickets(auth)
    assert ticket_ids
    cart_url = f"{CLIENT}/api/v1/clients/me/cart"
    added = requests.post(f"{cart_url}/items", headers=auth,
        json={"ticketId": ticket_ids[0], "passengerId": passenger["id"]}, timeout=20)
    assert added.status_code == 201, added.text
    item_id = added.json()["cartItemId"]
    order_id = str(uuid.uuid4())
    try:
        context = requests.get(f"{CLIENT}/internal/api/v1/clients/me/checkout-context",
            headers=auth, params={"cartItemIds": item_id}, timeout=20)
        assert context.status_code == 200, context.text
        assert context.json()["clientId"] == client_id
        assert context.json()["cartItems"][0]["cartItemId"] == item_id
        assert str(passenger["id"]) in context.json()["passengers"]

        clear_url = f"{CLIENT}/internal/api/v1/clients/{client_id}/cart/clear-for-order"
        orders_headers = bearer(service_token("orders-service", os.environ["ORDERS_SERVICE_CLIENT_SECRET"]))
        request = {"orderId": order_id, "cartItemIds": [item_id]}
        assert requests.post(clear_url, json=request, timeout=20).status_code == 401
        assert requests.post(clear_url, headers=auth, json=request, timeout=20).status_code == 403
        cleared = requests.post(clear_url, headers=orders_headers, json=request, timeout=20)
        assert cleared.status_code == 200, cleared.text
        assert cleared.json()["removedCartItems"][0]["cartItemId"] == item_id
        assert requests.get(cart_url, headers=auth, timeout=20).json() == []
        repeated_clear = requests.post(clear_url, headers=orders_headers, json=request, timeout=20)
        assert repeated_clear.status_code == 200 and repeated_clear.json() == cleared.json()
        mismatched_clear = requests.post(clear_url, headers=orders_headers,
            json={"orderId": order_id, "cartItemIds": [str(uuid.uuid4())]}, timeout=20)
        assert mismatched_clear.status_code == 409

        restore_url = f"{CLIENT}/internal/api/v1/clients/{client_id}/cart/restore-for-order"
        restore_request = {"orderId": order_id, "cartItems": cleared.json()["removedCartItems"]}
        restored = requests.post(restore_url, headers=orders_headers, json=restore_request, timeout=20)
        assert restored.status_code == 200, restored.text
        assert restored.json()["restoredCartItemIds"] == [item_id]
        repeated_restore = requests.post(restore_url, headers=orders_headers, json=restore_request, timeout=20)
        assert repeated_restore.status_code == 200 and repeated_restore.json() == restored.json()
        mismatched_restore = {"orderId": order_id, "cartItems": [{**cleared.json()["removedCartItems"][0], "passengerId": passenger["id"] + 1}]}
        assert requests.post(restore_url, headers=orders_headers, json=mismatched_restore, timeout=20).status_code == 409
        restored_cart_item = requests.get(cart_url, headers=auth, timeout=20).json()[0]
        assert restored_cart_item["cartItemId"] == item_id
        assert restored_cart_item["createdAt"] == cleared.json()["removedCartItems"][0]["createdAt"]
    finally:
        requests.delete(f"{cart_url}/items/{item_id}", headers=auth, timeout=20)
        requests.delete(f"{CLIENT}/api/v1/clients/me/passengers/{passenger['id']}", headers=auth, timeout=20)


def test_base_user_group_is_default_and_has_base_roles():
    admin = bearer(admin_token())
    default_groups = requests.get(
        f"{KEYCLOAK}/admin/realms/{REALM}/default-groups", headers=admin, timeout=20
    )
    assert default_groups.status_code == 200, default_groups.text
    group = next((item for item in default_groups.json() if item.get("name") == "rb:base_user"), None)
    assert group is not None, "rb:base_user must be assigned to newly registered users by default"

    role_mappings = requests.get(
        f"{KEYCLOAK}/admin/realms/{REALM}/groups/{group['id']}/role-mappings/realm",
        headers=admin,
        timeout=20,
    )
    assert role_mappings.status_code == 200, role_mappings.text
    role_names = {item.get("name") for item in role_mappings.json()}
    assert {
        "rb:clientsSrv:baseUse",
        "rb:ticketsSrv:baseUse",
        "rb:bookingSrv:baseUse",
        "rb:ratingSrv:baseUse",
        "rb:ordersSrv:baseUse",
        "rb:paymentsSrv:baseUse",
    }.issubset(role_names)

    test_users = requests.get(
        f"{KEYCLOAK}/admin/realms/{REALM}/users",
        headers=admin,
        params={"username": os.environ["TEST_USER_USERNAME"], "exact": "true"},
        timeout=20,
    )
    assert test_users.status_code == 200, test_users.text
    assert test_users.json(), "The configured development user must exist"
    user_id = test_users.json()[0]["id"]
    memberships = requests.get(
        f"{KEYCLOAK}/admin/realms/{REALM}/users/{user_id}/groups",
        headers=admin,
        timeout=20,
    )
    assert memberships.status_code == 200, memberships.text
    assert any(item.get("id") == group["id"] for item in memberships.json())


def test_protected_endpoints_reject_user_without_roles():
    with temporary_user() as user:
        headers = user["headers"]
        assert requests.get(f"{CLIENT}/api/v1/clients/me", headers=headers, timeout=20).status_code == 403
        assert requests.get(f"{TICKETS}/api/v1/tickets/{TEST_TICKETS[0]}", headers=headers, timeout=20).status_code == 403
        assert requests.get(f"{TICKETS}/api/v1/tickets/ticket-types", headers=headers, timeout=20).status_code == 200
        assert requests.post(f"{TICKETS}/api/v1/tickets/batch-check", headers=headers,
                             json={"ticketIds": [TEST_TICKETS[0]]}, timeout=20).status_code == 403
        assert requests.post(f"{BOOKING}/api/v1/bookings/availability-checks", headers=headers,
                             json={"ticketId": TEST_TICKETS[0]}, timeout=20).status_code == 403
        assert requests.get(f"{PAYMENTS}/api/v1/payments/sessions/{uuid.uuid4()}", headers=headers, timeout=20).status_code == 403
        assert requests.get(f"{ORDERS}/api/v1/orders/{uuid.uuid4()}", headers=headers, timeout=20).status_code == 403
        assert requests.get(f"{ORDERS}/api/v1/orders", headers=headers, timeout=20).status_code == 403
        assert requests.post(f"{ORDERS}/internal/api/v1/orders/{uuid.uuid4()}/start", timeout=20).status_code == 401
        assert requests.post(f"{ORDERS}/internal/api/v1/orders/{uuid.uuid4()}/start", headers={"X-Conductor-Internal-Key": os.environ["ORDERS_CONDUCTOR_API_KEY"]}, timeout=20).status_code == 404



async def wait_for_result(js, subject, event_id, timeout=45):
    conductor_subjects = {
        "railway.booking.orders.booking.completed",
        "railway.booking.orders.booking.confirmation.completed",
        "railway.booking.orders.booking.cancellation.completed",
        "railway.payments.orders.session.created",
        "railway.payments.orders.payment.succeeded",
        "railway.payments.orders.payment.session.expired",
        "railway.payments.orders.cancellation.completed",
        "railway.template.orders.fulfillment.completed",
        "railway.notification.orders.delivery.completed",
    }
    stream = "RAILWAY_" + subject.removeprefix("railway.").replace(".", "_").upper() if subject in conductor_subjects else "RAILWAY_EVENTS"
    sub = await js.pull_subscribe(
        subject, stream=stream, config=ConsumerConfig(deliver_policy=DeliverPolicy.LAST)
    )
    deadline = time.monotonic() + timeout
    try:
        while time.monotonic() < deadline:
            try:
                messages = await sub.fetch(10, timeout=0.5)
            except Exception:
                continue
            matched = None
            for message in messages:
                payload = json.loads(message.data)
                await message.ack()
                if matched is None and payload.get("causationId") == event_id:
                    matched = payload
            if matched is not None:
                return matched
        raise AssertionError(f"No response event for {event_id} on {subject}")
    finally:
        await sub.unsubscribe()


async def publish_event(js, event_type, subject, order_id, ticket_ids, event_id=None, correlation_id=None):
    event_id = event_id or str(uuid.uuid4())
    envelope = {
        "eventId": event_id,
        "eventType": event_type,
        "schemaVersion": 1,
        "occurredAt": datetime.now(timezone.utc).isoformat(),
        "correlationId": correlation_id or str(uuid.uuid4()),
        "causationId": None,
        "payload": {"orderId": order_id, "ticketIds": ticket_ids},
    }
    await js.publish(subject, json.dumps(envelope).encode(), headers={"Nats-Msg-Id": str(uuid.uuid4())})
    return event_id, envelope


async def duplicate_publish(js, subject, envelope):
    await js.publish(subject, json.dumps(envelope).encode(), headers={"Nats-Msg-Id": str(uuid.uuid4())})


async def wait_for_order_event(js, subject, order_id, timeout=45):
    conductor_subjects = {
        "railway.payments.orders.payment.session.expired",
        "railway.payments.orders.payment.succeeded",
    }
    stream = "RAILWAY_" + subject.removeprefix("railway.").replace(".", "_").upper() if subject in conductor_subjects else "RAILWAY_EVENTS"
    sub = await js.pull_subscribe(
        subject, stream=stream, config=ConsumerConfig(deliver_policy=DeliverPolicy.LAST)
    )
    deadline = time.monotonic() + timeout
    try:
        while time.monotonic() < deadline:
            try:
                messages = await sub.fetch(10, timeout=0.5)
            except Exception:
                continue
            matched = None
            for message in messages:
                payload = json.loads(message.data)
                await message.ack()
                if matched is None and payload.get("payload", {}).get("orderId") == order_id:
                    matched = payload
            if matched is not None:
                return matched
        raise AssertionError(f"No event for order {order_id} on {subject}")
    finally:
        await sub.unsubscribe()


def inbox_row(booking_db_config, event_id):
    with db(booking_db_config) as connection:
        return connection.execute(
            "select processing_state_id, attempts, last_error from inbox_messages where event_id = %s",
            (event_id,),
        ).fetchone()


def wait_for_inbox(booking_db_config, event_id, states=(3, 5), timeout=35):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        row = inbox_row(booking_db_config, event_id)
        if row and row[0] in states:
            return row
        time.sleep(0.2)
    raise AssertionError(f"Inbox event {event_id} did not reach a terminal state")


@pytest.mark.asyncio
async def test_nats_booking_confirmation_refund_and_duplicate_delivery(auth, booking_db_config):
    ticket_ids = free_tickets(auth, count=2)
    if len(ticket_ids) < 2:
        pytest.skip("At least two free fixture tickets are required for NATS state-machine test")
    order_id = str(uuid.uuid4())
    nc = await nats.connect(NATS)
    js = nc.jetstream()
    try:
        request_id, request = await publish_event(js, "BookingRequested", "railway.orders.booking.requested", order_id, ticket_ids)
        await duplicate_publish(js, "railway.orders.booking.requested", request)
        result = await wait_for_result(js, "railway.booking.orders.booking.completed", request_id)
        assert result["eventType"] == "BookingCompleted" and result["payload"]["success"] is True, result
        assert all(availability(auth, ticket_id)["bookingState"] == "LOCKED" for ticket_id in ticket_ids)
        assert wait_for_inbox(booking_db_config, request_id)[0] == 3

        repeat_request_id, _ = await publish_event(js, "BookingRequested", "railway.orders.booking.requested", order_id, ticket_ids)
        repeat_request = await wait_for_result(js, "railway.booking.orders.booking.completed", repeat_request_id)
        assert repeat_request["payload"]["success"] is True

        confirm_id, _ = await publish_event(js, "BookingConfirmed", "railway.orders.booking.confirmed", order_id, ticket_ids)
        confirm_result = await wait_for_result(js, "railway.booking.orders.booking.confirmation.completed", confirm_id)
        assert confirm_result["eventType"] == "BookingConfirmationCompleted" and confirm_result["payload"]["success"] is True
        assert all(availability(auth, ticket_id)["bookingState"] == "BOOKED" for ticket_id in ticket_ids)

        repeat_confirm_id, _ = await publish_event(js, "BookingConfirmed", "railway.orders.booking.confirmed", order_id, ticket_ids)
        repeat_confirm = await wait_for_result(js, "railway.booking.orders.booking.confirmation.completed", repeat_confirm_id)
        assert repeat_confirm["payload"]["success"] is True

        request_after_confirm_id, _ = await publish_event(js, "BookingRequested", "railway.orders.booking.requested", order_id, ticket_ids)
        request_after_confirm = await wait_for_result(js, "railway.booking.orders.booking.completed", request_after_confirm_id)
        assert request_after_confirm["payload"]["success"] is True

        refund_id, refund = await publish_event(js, "RefundRequested", "railway.orders.refund.requested", order_id, ticket_ids)
        await duplicate_publish(js, "railway.orders.refund.requested", refund)
        refund_result = await wait_for_result(js, "railway.booking.orders.refund.completed", refund_id)
        assert refund_result["eventType"] == "RefundCompleted" and refund_result["payload"]["success"] is True
        assert all(availability(auth, ticket_id)["bookingState"] == "FREE" for ticket_id in ticket_ids)

        repeat_refund_id, _ = await publish_event(js, "RefundRequested", "railway.orders.refund.requested", order_id, ticket_ids)
        repeat_refund = await wait_for_result(js, "railway.booking.orders.refund.completed", repeat_refund_id)
        assert repeat_refund["payload"]["success"] is True

        after_refund_id, _ = await publish_event(js, "BookingRequested", "railway.orders.booking.requested", order_id, ticket_ids)
        after_refund = await wait_for_result(js, "railway.booking.orders.booking.completed", after_refund_id)
        assert after_refund["payload"]["success"] is False
        assert after_refund["payload"]["reason"] == "ORDER_ALREADY_REFUNDED"
        assert all(availability(auth, ticket_id)["bookingState"] == "FREE" for ticket_id in ticket_ids)

        with db(booking_db_config) as connection:
            duplicate_inbox = connection.execute("select count(*) from inbox_messages where event_id = %s", (request_id,)).fetchone()[0]
            duplicate_outbox = connection.execute("select count(*) from outbox_messages where payload->>'causationId' = %s", (request_id,)).fetchone()[0]
            outbox_state = connection.execute(
                "select processing_state_id, attempts, published_at from outbox_messages where payload->>'causationId' = %s",
                (request_id,),
            ).fetchone()
            history_count = connection.execute(
                "select count(*) from booking_histories h join bookings b using (booking_id) where b.ticket_id = %s and h.booking_order_id = %s",
                (ticket_ids[0], order_id),
            ).fetchone()[0]
        assert duplicate_inbox == 1
        assert duplicate_outbox == 1
        assert outbox_state[0] == 3 and outbox_state[2] is not None
        assert history_count == 3
    finally:
        for ticket_id in ticket_ids:
            try:
                state = availability(auth, ticket_id)
                if state.get("bookingState") == "LOCKED":
                    confirm_id, _ = await publish_event(js, "BookingConfirmed", "railway.orders.booking.confirmed", order_id, [ticket_id])
                    await wait_for_result(js, "railway.booking.orders.booking.confirmation.completed", confirm_id, timeout=20)
                    state = availability(auth, ticket_id)
                if state.get("bookingState") == "BOOKED":
                    refund_id, _ = await publish_event(js, "RefundRequested", "railway.orders.refund.requested", order_id, [ticket_id])
                    await wait_for_result(js, "railway.booking.orders.refund.completed", refund_id, timeout=20)
            except Exception:
                pass
        await nc.drain()


@pytest.mark.asyncio
async def test_nats_booking_cancellation_tombstone_and_stale_order(auth, booking_db_config):
    selected = free_tickets(auth, count=3)
    if len(selected) < 3:
        pytest.skip("At least three free fixture tickets are required for cancellation tests")
    locked_ticket, booked_ticket, stale_ticket = selected
    order_locked, order_booked, order_owner, order_stale = [str(uuid.uuid4()) for _ in range(4)]
    nc = await nats.connect(NATS)
    js = nc.jetstream()
    try:
        event_id, envelope = await publish_event(js, "BookingCancelled", "railway.orders.booking.cancel.requested",
            str(uuid.uuid4()), [str(uuid.uuid4())])
        await duplicate_publish(js, "railway.orders.booking.cancel.requested", envelope)
        result = await wait_for_result(js, "railway.booking.orders.booking.cancellation.completed", event_id)
        assert result["payload"]["success"] is True

        early_order = result["payload"]["orderId"]
        delayed_id, _ = await publish_event(js, "BookingRequested", "railway.orders.booking.requested", early_order, [str(uuid.uuid4())])
        delayed = await wait_for_result(js, "railway.booking.orders.booking.completed", delayed_id)
        assert delayed["payload"]["success"] is False
        assert delayed["payload"]["reason"] == "ORDER_CANCELLED"

        lock_id, _ = await publish_event(js, "BookingRequested", "railway.orders.booking.requested", order_locked, [locked_ticket])
        assert (await wait_for_result(js, "railway.booking.orders.booking.completed", lock_id))["payload"]["success"] is True
        cancel_id, cancel = await publish_event(js, "BookingCancelled", "railway.orders.booking.cancel.requested", order_locked, [locked_ticket])
        await duplicate_publish(js, "railway.orders.booking.cancel.requested", cancel)
        cancelled = await wait_for_result(js, "railway.booking.orders.booking.cancellation.completed", cancel_id)
        assert cancelled["payload"]["success"] is True
        assert availability(auth, locked_ticket)["bookingState"] == "FREE"
        with db(booking_db_config) as connection:
            assert connection.execute("select count(*) from outbox_messages where payload->>'causationId' = %s", (cancel_id,)).fetchone()[0] == 1

        book_id, _ = await publish_event(js, "BookingRequested", "railway.orders.booking.requested", order_booked, [booked_ticket])
        assert (await wait_for_result(js, "railway.booking.orders.booking.completed", book_id))["payload"]["success"] is True
        confirm_id, _ = await publish_event(js, "BookingConfirmed", "railway.orders.booking.confirmed", order_booked, [booked_ticket])
        assert (await wait_for_result(js, "railway.booking.orders.booking.confirmation.completed", confirm_id))["payload"]["success"] is True
        cancel_booked_id, _ = await publish_event(js, "BookingCancelled", "railway.orders.booking.cancel.requested", order_booked, [booked_ticket])
        assert (await wait_for_result(js, "railway.booking.orders.booking.cancellation.completed", cancel_booked_id))["payload"]["success"] is True
        assert availability(auth, booked_ticket)["bookingState"] == "FREE"

        owner_id, _ = await publish_event(js, "BookingRequested", "railway.orders.booking.requested", order_owner, [stale_ticket])
        assert (await wait_for_result(js, "railway.booking.orders.booking.completed", owner_id))["payload"]["success"] is True
        stale_cancel_id, _ = await publish_event(js, "BookingCancelled", "railway.orders.booking.cancel.requested", order_stale, [stale_ticket])
        stale_cancel = await wait_for_result(js, "railway.booking.orders.booking.cancellation.completed", stale_cancel_id)
        assert stale_cancel["payload"]["success"] is True
        assert availability(auth, stale_ticket)["bookingState"] == "LOCKED"
        actual_cancel_id, _ = await publish_event(js, "BookingCancelled", "railway.orders.booking.cancel.requested", order_owner, [stale_ticket])
        assert (await wait_for_result(js, "railway.booking.orders.booking.cancellation.completed", actual_cancel_id))["payload"]["success"] is True
        assert availability(auth, stale_ticket)["bookingState"] == "FREE"
    finally:
        await nc.drain()


@pytest.mark.asyncio
async def test_nats_booking_request_rejects_unknown_ticket(auth):
    ticket_id = str(uuid.uuid4())
    order_id = str(uuid.uuid4())
    assert availability(auth, ticket_id)["exists"] is False
    nc = await nats.connect(NATS)
    js = nc.jetstream()
    try:
        event_id, _ = await publish_event(
            js, "BookingRequested", "railway.orders.booking.requested", order_id, [ticket_id]
        )
        result = await wait_for_result(js, "railway.booking.orders.booking.completed", event_id)
        assert result["payload"]["success"] is False
        assert result["payload"]["reason"] == "TICKET_NOT_FOUND"
        assert availability(auth, ticket_id)["exists"] is False
    finally:
        try:
            state = availability(auth, ticket_id)
            if state.get("bookingState") == "LOCKED":
                confirm_id, _ = await publish_event(js, "BookingConfirmed", "railway.orders.booking.confirmed", order_id, [ticket_id])
                await wait_for_result(js, "railway.booking.orders.booking.confirmation.completed", confirm_id, timeout=20)
                state = availability(auth, ticket_id)
            if state.get("bookingState") == "BOOKED":
                refund_id, _ = await publish_event(js, "RefundRequested", "railway.orders.refund.requested", order_id, [ticket_id])
                await wait_for_result(js, "railway.booking.orders.refund.completed", refund_id, timeout=20)
        except Exception:
            pass
        await nc.drain()


@pytest.mark.asyncio
async def test_nats_business_failures_and_multi_ticket_atomicity(auth, booking_db_config):
    selected = free_tickets(auth, count=3)
    if len(selected) < 3:
        pytest.skip("At least three free fixture tickets are required for atomicity test")
    first, second, third = selected
    order_a, order_b = str(uuid.uuid4()), str(uuid.uuid4())
    nc = await nats.connect(NATS)
    js = nc.jetstream()
    try:
        missing_ticket = str(uuid.uuid4())
        missing_confirm_id, _ = await publish_event(js, "BookingConfirmed", "railway.orders.booking.confirmed", order_a, [missing_ticket])
        missing_confirm = await wait_for_result(js, "railway.booking.orders.booking.confirmation.completed", missing_confirm_id)
        assert missing_confirm["payload"]["success"] is False
        assert missing_confirm["payload"]["reason"] == "BOOKING_LOCK_EXPIRED"
        missing_refund_id, _ = await publish_event(js, "RefundRequested", "railway.orders.refund.requested", order_a, [missing_ticket])
        missing_refund = await wait_for_result(js, "railway.booking.orders.refund.completed", missing_refund_id)
        assert missing_refund["payload"]["success"] is False
        assert missing_refund["payload"]["reason"] == "INVALID_BOOKING_STATE"

        event_a, _ = await publish_event(js, "BookingRequested", "railway.orders.booking.requested", order_a, [first])
        assert (await wait_for_result(js, "railway.booking.orders.booking.completed", event_a))["payload"]["success"] is True

        event_b, _ = await publish_event(js, "BookingRequested", "railway.orders.booking.requested", order_b, [first, second])
        failed_booking = await wait_for_result(js, "railway.booking.orders.booking.completed", event_b)
        assert failed_booking["payload"]["success"] is False
        assert failed_booking["payload"]["reason"] == "TICKET_ALREADY_LOCKED"
        assert wait_for_inbox(booking_db_config, event_b)[0] == 3
        assert availability(auth, first)["bookingState"] == "LOCKED"
        assert availability(auth, second)["bookingState"] == "FREE"

        wrong_confirm_id, _ = await publish_event(js, "BookingConfirmed", "railway.orders.booking.confirmed", order_b, [first, second])
        wrong_confirm = await wait_for_result(js, "railway.booking.orders.booking.confirmation.completed", wrong_confirm_id)
        assert wrong_confirm["payload"]["success"] is False
        assert wrong_confirm["payload"]["reason"] == "BOOKING_LOCK_EXPIRED"
        assert availability(auth, first)["bookingState"] == "LOCKED"
        assert availability(auth, second)["bookingState"] == "FREE"

        wrong_refund_id, _ = await publish_event(js, "RefundRequested", "railway.orders.refund.requested", order_a, [first, second])
        wrong_refund = await wait_for_result(js, "railway.booking.orders.refund.completed", wrong_refund_id)
        assert wrong_refund["payload"]["success"] is False
        assert wrong_refund["payload"]["reason"] == "INVALID_BOOKING_STATE"
        assert availability(auth, first)["bookingState"] == "LOCKED"
        assert availability(auth, second)["bookingState"] == "FREE"

        confirm_id, _ = await publish_event(js, "BookingConfirmed", "railway.orders.booking.confirmed", order_a, [first])
        confirmed = await wait_for_result(js, "railway.booking.orders.booking.confirmation.completed", confirm_id)
        assert confirmed["payload"]["success"] is True

        booked_ticket_request_id, _ = await publish_event(js, "BookingRequested", "railway.orders.booking.requested", order_b, [first])
        booked_ticket_request = await wait_for_result(js, "railway.booking.orders.booking.completed", booked_ticket_request_id)
        assert booked_ticket_request["payload"]["success"] is False
        assert booked_ticket_request["payload"]["reason"] == "TICKET_ALREADY_BOOKED"
        assert availability(auth, first)["bookingState"] == "BOOKED"

        partial_refund_id, _ = await publish_event(js, "RefundRequested", "railway.orders.refund.requested", order_a, [first, second])
        partial_refund = await wait_for_result(js, "railway.booking.orders.refund.completed", partial_refund_id)
        assert partial_refund["payload"]["success"] is False
        assert partial_refund["payload"]["reason"] == "INVALID_BOOKING_STATE"
        assert availability(auth, first)["bookingState"] == "BOOKED"
        assert availability(auth, second)["bookingState"] == "FREE"

        wrong_order_refund_id, _ = await publish_event(js, "RefundRequested", "railway.orders.refund.requested", order_b, [first])
        wrong_order_refund = await wait_for_result(js, "railway.booking.orders.refund.completed", wrong_order_refund_id)
        assert wrong_order_refund["payload"]["success"] is False
        assert wrong_order_refund["payload"]["reason"] == "INVALID_BOOKING_STATE"

        refund_id, _ = await publish_event(js, "RefundRequested", "railway.orders.refund.requested", order_a, [first])
        refunded = await wait_for_result(js, "railway.booking.orders.refund.completed", refund_id)
        assert refunded["payload"]["success"] is True
        assert availability(auth, first)["bookingState"] == "FREE"
        assert availability(auth, second)["bookingState"] == "FREE"
        assert availability(auth, third)["bookingState"] == "FREE"
    finally:
        for ticket_id in selected:
            state = availability(auth, ticket_id)
            if state.get("bookingState") == "LOCKED":
                try:
                    cleanup_order = order_a if ticket_id == first else order_b
                    event_id, _ = await publish_event(js, "BookingConfirmed", "railway.orders.booking.confirmed", cleanup_order, [ticket_id])
                    await wait_for_result(js, "railway.booking.orders.booking.confirmation.completed", event_id, timeout=20)
                    refund_id, _ = await publish_event(js, "RefundRequested", "railway.orders.refund.requested", cleanup_order, [ticket_id])
                    await wait_for_result(js, "railway.booking.orders.refund.completed", refund_id, timeout=20)
                except Exception:
                    pass
            elif state.get("bookingState") == "BOOKED":
                try:
                    cleanup_order = order_a if ticket_id == first else order_b
                    refund_id, _ = await publish_event(js, "RefundRequested", "railway.orders.refund.requested", cleanup_order, [ticket_id])
                    await wait_for_result(js, "railway.booking.orders.refund.completed", refund_id, timeout=20)
                except Exception:
                    pass
        await nc.drain()


@pytest.mark.asyncio
async def test_nats_inbox_retries_transient_processing_error(auth, booking_db_config, booking_migrator_db_config):
    ticket_ids = free_tickets(auth)
    if not ticket_ids:
        pytest.skip("No free fixture ticket is available for Inbox retry test")
    ticket_id = ticket_ids[0]
    order_id = str(uuid.uuid4())
    nc = await nats.connect(NATS)
    js = nc.jetstream()
    changed = False
    event_id = None
    try:
        with db(booking_migrator_db_config) as connection:
            connection.execute("update booking_states set code = 'FREE_RETRY_TEST' where code = 'FREE'")
        changed = True

        event_id, _ = await publish_event(
            js, "BookingRequested", "railway.orders.booking.requested", order_id, [ticket_id]
        )
        deadline = time.monotonic() + 25
        first_attempt = None
        while time.monotonic() < deadline:
            first_attempt = inbox_row(booking_db_config, event_id)
            if first_attempt and first_attempt[0] == 4:
                break
            time.sleep(0.5)
        assert first_attempt is not None and first_attempt[0] == 4, first_attempt
        assert first_attempt[1] == 1
        assert "Booking state is missing: FREE" in first_attempt[2]

        with db(booking_migrator_db_config) as connection:
            connection.execute("update booking_states set code = 'FREE' where code = 'FREE_RETRY_TEST'")
        changed = False

        result = await wait_for_result(js, "railway.booking.orders.booking.completed", event_id, timeout=55)
        assert result["payload"]["success"] is True, result
        final_row = wait_for_inbox(booking_db_config, event_id, states=(3,), timeout=5)
        assert final_row[1] >= 2
        assert availability(auth, ticket_id)["bookingState"] == "LOCKED"

        confirm_id, _ = await publish_event(
            js, "BookingConfirmed", "railway.orders.booking.confirmed", order_id, [ticket_id]
        )
        confirmed = await wait_for_result(js, "railway.booking.orders.booking.confirmation.completed", confirm_id)
        assert confirmed["payload"]["success"] is True
        refund_id, _ = await publish_event(
            js, "RefundRequested", "railway.orders.refund.requested", order_id, [ticket_id]
        )
        refunded = await wait_for_result(js, "railway.booking.orders.refund.completed", refund_id)
        assert refunded["payload"]["success"] is True
        assert availability(auth, ticket_id)["bookingState"] == "FREE"
    finally:
        if changed:
            with db(booking_migrator_db_config) as connection:
                connection.execute("update booking_states set code = 'FREE' where code = 'FREE_RETRY_TEST'")
        try:
            if event_id is not None:
                wait_for_inbox(booking_db_config, event_id, states=(3, 5), timeout=55)
            state = availability(auth, ticket_id)
            if state.get("bookingState") == "LOCKED":
                confirm_id, _ = await publish_event(js, "BookingConfirmed", "railway.orders.booking.confirmed", order_id, [ticket_id])
                await wait_for_result(js, "railway.booking.orders.booking.confirmation.completed", confirm_id, timeout=20)
                state = availability(auth, ticket_id)
            if state.get("bookingState") == "BOOKED":
                refund_id, _ = await publish_event(js, "RefundRequested", "railway.orders.refund.requested", order_id, [ticket_id])
                await wait_for_result(js, "railway.booking.orders.refund.completed", refund_id, timeout=20)
        except Exception:
            pass
        await nc.drain()


@pytest.mark.asyncio
@pytest.mark.parametrize("case", [
    "invalid-json",
    "invalid-uuid",
    "unknown-event-type",
    "empty-ticket-list",
    "duplicate-ticket-ids",
    "too-many-ticket-ids",
    "missing-order-id",
    "missing-ticket-ids",
    "null-ticket-id",
    "missing-event-id",
    "missing-event-type",
    "missing-payload",
    "invalid-event-id",
])
async def test_nats_invalid_messages_are_terminally_rejected(case, booking_db_config):
    nc = await nats.connect(NATS)
    js = nc.jetstream()
    event_id = str(uuid.uuid4())
    if case == "invalid-json":
        raw = b"{not-json-" + uuid.uuid4().hex.encode()
        digest = bytearray(hashlib.md5(raw).digest())
        digest[6] = (digest[6] & 0x0F) | 0x30
        digest[8] = (digest[8] & 0x3F) | 0x80
        event_id = str(uuid.UUID(bytes=bytes(digest)))
        await js.publish("railway.orders.booking.requested", raw, headers={"Nats-Msg-Id": str(uuid.uuid4())})
    else:
        body = {"orderId": str(uuid.uuid4()), "ticketIds": [str(uuid.uuid4())]}
        event_type = "BookingRequested"
        if case == "invalid-uuid":
            body["orderId"] = "not-a-uuid"
        elif case == "unknown-event-type":
            event_type = "NotARealBookingEvent"
        elif case == "empty-ticket-list":
            body["ticketIds"] = []
        elif case == "duplicate-ticket-ids":
            repeated = str(uuid.uuid4())
            body["ticketIds"] = [repeated, repeated]
        elif case == "too-many-ticket-ids":
            body["ticketIds"] = [str(uuid.uuid4()) for _ in range(201)]
        elif case == "missing-order-id":
            body.pop("orderId")
        elif case == "missing-ticket-ids":
            body.pop("ticketIds")
        elif case == "null-ticket-id":
            body["ticketIds"] = [None]
        envelope = {
            "eventId": event_id, "eventType": event_type, "schemaVersion": 1,
            "occurredAt": datetime.now(timezone.utc).isoformat(),
            "correlationId": str(uuid.uuid4()), "causationId": None, "payload": body,
        }
        if case in ("missing-event-id", "missing-event-type", "missing-payload", "invalid-event-id"):
            if case == "missing-event-id":
                envelope.pop("eventId")
            elif case == "missing-event-type":
                envelope.pop("eventType")
            elif case == "missing-payload":
                envelope.pop("payload")
            else:
                envelope["eventId"] = "not-a-uuid"
            raw = json.dumps(envelope).encode()
            digest = bytearray(hashlib.md5(raw).digest())
            digest[6] = (digest[6] & 0x0F) | 0x30
            digest[8] = (digest[8] & 0x3F) | 0x80
            event_id = str(uuid.UUID(bytes=bytes(digest)))
            await js.publish("railway.orders.booking.requested", raw, headers={"Nats-Msg-Id": str(uuid.uuid4())})
        else:
            await js.publish("railway.orders.booking.requested", json.dumps(envelope).encode(), headers={"Nats-Msg-Id": str(uuid.uuid4())})
    try:
        row = wait_for_inbox(booking_db_config, event_id, states=(5,), timeout=35)
        assert row[0] == 5
        assert row[1] == 1
        assert row[2]
        with db(booking_db_config) as connection:
            outbox_count = connection.execute(
                "select count(*) from outbox_messages where payload->>'causationId' = %s", (event_id,)
            ).fetchone()[0]
        assert outbox_count == 0
    finally:
        await nc.drain()


@pytest.mark.asyncio
async def test_payments_invalid_command_is_terminal(auth, payments_db_config):
    nc = await nats.connect(NATS)
    js = nc.jetstream()
    event_id = str(uuid.uuid4())
    order_id = str(uuid.uuid4())
    command = {
        "eventId": event_id, "eventType": "CreatePaymentSession", "schemaVersion": 1,
        "occurredAt": datetime.now(timezone.utc).isoformat(), "correlationId": order_id,
        "workflowInstanceId": str(uuid.uuid4()),
        "payload": {"orderId": order_id, "clientId": 900000, "amount": "10.00", "currencyCode": "EUR",
            "taskRefName": "create_payment_session", "paymentTaskRefName": "wait_for_payment"},
    }
    try:
        await js.publish("railway.orders.payments.session.requested", json.dumps(command).encode(), headers={"Nats-Msg-Id": event_id})
        deadline = time.monotonic() + 30
        row = None
        while time.monotonic() < deadline:
            with db(payments_db_config) as connection:
                row = connection.execute("select processing_state_id, attempts, last_error from inbox_messages where event_id = %s", (event_id,)).fetchone()
            if row and row[0] == 5:
                break
            await asyncio.sleep(0.2)
        assert row is not None and row[0] == 5
        assert row[1] == 1
        assert "Invalid CreatePaymentSession payload" in row[2]
        with db(payments_db_config) as connection:
            assert connection.execute("select count(*) from payment_sessions where order_id = %s", (order_id,)).fetchone()[0] == 0
            assert connection.execute("select count(*) from outbox_messages where payload->>'causationId' = %s", (event_id,)).fetchone()[0] == 0
    finally:
        await nc.drain()


@pytest.mark.asyncio
async def test_payments_session_attempts_cancellation_and_idempotency(auth, payments_db_config, payments_migrator_db_config):
    nc = await nats.connect(NATS)
    js = nc.jetstream()
    subject = jwt_subject(auth)
    async def create_session():
        order_id = str(uuid.uuid4())
        event_id = str(uuid.uuid4())
        # Deliberately synthetic: Payments must publish its domain events even
        # when this command is not backed by a live Conductor workflow.
        workflow_id = str(uuid.uuid4())
        command = {
            "eventId": event_id, "eventType": "CreatePaymentSession", "schemaVersion": 1,
            "occurredAt": datetime.now(timezone.utc).isoformat(), "correlationId": order_id,
            "workflowInstanceId": workflow_id,
            "payload": {"orderId": order_id, "clientId": 900000, "clientSubject": subject,
                "amount": "25.50", "currencyCode": "EUR", "taskRefName": "create_payment_session", "paymentTaskRefName": "wait_for_payment"},
        }
        await js.publish("railway.orders.payments.session.requested", json.dumps(command).encode(), headers={"Nats-Msg-Id": event_id})
        await js.publish("railway.orders.payments.session.requested", json.dumps(command).encode(), headers={"Nats-Msg-Id": str(uuid.uuid4())})
        result = await wait_for_result(js, "railway.payments.orders.session.created", event_id)
        assert result["payload"]["success"] is True
        return order_id, result["payload"]["paymentSessionId"], workflow_id
    try:
        order_id, session_id, workflow_id = await create_session()
        with db(payments_db_config) as connection:
            inbox_count = connection.execute("select count(*) from inbox_messages where event_type = 'CreatePaymentSession' and payload->'payload'->>'orderId' = %s", (order_id,)).fetchone()[0]
            outbox_count = connection.execute("select count(*) from outbox_messages where payload->>'eventType' = 'PaymentSessionCreated' and payload->'payload'->>'orderId' = %s", (order_id,)).fetchone()[0]
        assert inbox_count == 1 and outbox_count == 1
        url = f"{PAYMENTS}/api/v1/payments/sessions/{session_id}"
        current = requests.get(url, headers=auth, timeout=20)
        assert current.status_code == 200, current.text
        assert current.json()["status"] == "OPEN"
        assert requests.get(url, timeout=20).status_code == 401

        attempt_url = f"{url}/attempts"
        failed = requests.post(attempt_url, headers={**auth, "Idempotency-Key": "attempt-failed"},
            json={"outcome": "FAILURE"}, timeout=20)
        assert failed.status_code == 200 and failed.json()["attemptStatus"] == "FAILED"
        repeated_failure = requests.post(attempt_url, headers={**auth, "Idempotency-Key": "attempt-failed"},
            json={"outcome": "FAILURE"}, timeout=20)
        assert repeated_failure.status_code == 200 and repeated_failure.json()["attemptStatus"] == "FAILED"
        mismatched_attempt = requests.post(attempt_url, headers={**auth, "Idempotency-Key": "attempt-failed"},
            json={"outcome": "SUCCESS"}, timeout=20)
        assert mismatched_attempt.status_code == 409
        assert requests.get(url, headers=auth, timeout=20).json()["status"] == "OPEN"
        assert requests.post(attempt_url, headers={**auth, "Idempotency-Key": "attempt-success"},
            json={"outcome": "SUCCESS"}, timeout=20).status_code == 200
        paid = requests.get(url, headers=auth, timeout=20)
        assert paid.status_code == 200 and paid.json()["status"] == "PAID"
        success_event = await wait_for_order_event(js, "railway.payments.orders.payment.succeeded", order_id)
        assert success_event["workflowId"] == workflow_id
        assert success_event["taskRefName"] == "wait_for_payment"
        assert requests.post(attempt_url, headers={**auth, "Idempotency-Key": "too-late"},
            json={"outcome": "SUCCESS"}, timeout=20).status_code == 409
        with db(payments_db_config) as connection:
            assert connection.execute("select count(*) from payment_transactions where payment_session_id = %s", (session_id,)).fetchone()[0] == 2

        cancel_event_id = str(uuid.uuid4())
        cancel = {"eventId": cancel_event_id, "eventType": "CancelPaymentSession", "schemaVersion": 1,
            "occurredAt": datetime.now(timezone.utc).isoformat(), "correlationId": order_id,
            "workflowInstanceId": str(uuid.uuid4()),
            "payload": {"orderId": order_id, "taskRefName": "cancel_payment_session"}}
        await js.publish("railway.orders.payments.session.cancel.requested", json.dumps(cancel).encode(), headers={"Nats-Msg-Id": cancel_event_id})
        refund_result = await wait_for_result(js, "railway.payments.orders.refund.completed", cancel_event_id)
        assert refund_result["payload"]["success"] is True
        cancelled = await wait_for_result(js, "railway.payments.orders.cancellation.completed", cancel_event_id)
        assert cancelled["payload"]["success"] is True and cancelled["payload"]["refunded"] is True
        assert requests.get(url, headers=auth, timeout=20).json()["status"] == "REFUNDED"
        with db(payments_db_config) as connection:
            assert connection.execute("select count(*) from payment_refunds", ()).fetchone()[0] >= 1

        second_order_id, second_session, _ = await create_session()
        assert requests.post(f"{PAYMENTS}/api/v1/payments/sessions/{second_session}/attempts", headers=auth,
            json={"outcome": "SUCCESS"}, timeout=20).status_code == 400
        assert requests.post(f"{PAYMENTS}/api/v1/payments/sessions/{second_session}/attempts", headers={**auth, "Idempotency-Key": "bad"},
            json={"outcome": "MAYBE"}, timeout=20).status_code == 400
        with temporary_user(["rb:paymentsSrv:baseUse"]) as other:
            assert requests.get(f"{PAYMENTS}/api/v1/payments/sessions/{second_session}", headers=other["headers"], timeout=20).status_code == 404

        cancel_open_id = str(uuid.uuid4())
        cancel_open = {"eventId": cancel_open_id, "eventType": "CancelPaymentSession", "schemaVersion": 1,
            "occurredAt": datetime.now(timezone.utc).isoformat(), "correlationId": second_order_id,
            "workflowInstanceId": str(uuid.uuid4()),
            "payload": {"orderId": second_order_id, "taskRefName": "cancel_open_session"}}
        await js.publish("railway.orders.payments.session.cancel.requested", json.dumps(cancel_open).encode(), headers={"Nats-Msg-Id": cancel_open_id})
        await js.publish("railway.orders.payments.session.cancel.requested", json.dumps(cancel_open).encode(), headers={"Nats-Msg-Id": str(uuid.uuid4())})
        await wait_for_result(js, "railway.payments.orders.cancellation.completed", cancel_open_id)
        assert requests.get(f"{PAYMENTS}/api/v1/payments/sessions/{second_session}", headers=auth, timeout=20).json()["status"] == "CANCELLED"
        assert requests.post(f"{PAYMENTS}/api/v1/payments/sessions/{second_session}/attempts", headers={**auth, "Idempotency-Key": "cancelled-attempt"},
            json={"outcome": "SUCCESS"}, timeout=20).status_code == 409
        with db(payments_db_config) as connection:
            cancellation_events = connection.execute("select count(*) from outbox_messages where payload->>'causationId' = %s", (cancel_open_id,)).fetchone()[0]
        assert cancellation_events == 1

        fourth_order = str(uuid.uuid4())
        fourth_command_id = str(uuid.uuid4())
        # A missing workflow must not suppress PaymentSessionExpired either.
        fourth_command = {"eventId": fourth_command_id, "eventType": "CreatePaymentSession", "schemaVersion": 1,
            "occurredAt": datetime.now(timezone.utc).isoformat(), "correlationId": fourth_order,
            "workflowInstanceId": str(uuid.uuid4()), "payload": {"orderId": fourth_order, "clientId": 900000,
                "clientSubject": subject, "amount": "10.00", "currencyCode": "EUR",
                "taskRefName": "create_payment_session", "paymentTaskRefName": "wait_for_payment"}}
        await js.publish("railway.orders.payments.session.requested", json.dumps(fourth_command).encode(), headers={"Nats-Msg-Id": fourth_command_id})
        fourth_created = await wait_for_result(js, "railway.payments.orders.session.created", fourth_command_id)
        fourth_session = fourth_created["payload"]["paymentSessionId"]
        with db(payments_migrator_db_config) as connection:
            connection.execute("update payment_sessions set created_at = now() - interval '2 minutes', expires_at = now() - interval '1 minute' where payment_session_id = %s", (fourth_session,))
        expired = await wait_for_order_event(js, "railway.payments.orders.payment.session.expired", fourth_order, timeout=35)
        assert expired["payload"]["success"] is False
        assert expired["taskRefName"] == "wait_for_payment"
        assert requests.get(f"{PAYMENTS}/api/v1/payments/sessions/{fourth_session}", headers=auth, timeout=20).json()["status"] == "EXPIRED"
        assert requests.post(f"{PAYMENTS}/api/v1/payments/sessions/{fourth_session}/attempts", headers={**auth, "Idempotency-Key": "expired-attempt"},
            json={"outcome": "SUCCESS"}, timeout=20).status_code == 409
    finally:
        await nc.drain()


def test_rating_calculations_bulk_validation_and_security(auth):
    currencies = requests.get(f"{RATING}/api/v1/rating/currencies", timeout=20)
    assert currencies.status_code == 200, currencies.text
    assert any(item["code"] == "EUR" and item["default"] is True for item in currencies.json())
    assert any(item["code"] == "USD" and item["minorUnits"] == 2 for item in currencies.json())
    assert requests.get(f"{RATING}/v3/api-docs", timeout=20).status_code == 200

    no_benefit = requests.post(
        f"{RATING}/api/v1/rating/calculate", headers=auth,
        json={"ticketId": TEST_TICKETS[0]}, timeout=20,
    )
    assert no_benefit.status_code == 200, no_benefit.text
    assert no_benefit.json()["basePrice"] == 1000.00
    assert no_benefit.json()["ticketTypeCoefficient"] == 1.0
    assert no_benefit.json()["benefitTypeCoefficient"] == 1.0
    assert no_benefit.json()["finalPrice"] == 1000.00
    assert no_benefit.json()["currency"] == "EUR"
    assert no_benefit.json()["ratePlanVersion"] == 1

    student = requests.post(
        f"{RATING}/api/v1/rating/calculate", headers=auth,
        json={"ticketId": TEST_TICKETS[2], "benefitType": "STUDENT"}, timeout=20,
    )
    assert student.status_code == 200, student.text
    assert student.json()["ticketTypeCoefficient"] == 1.6
    assert student.json()["benefitTypeCoefficient"] == 0.5
    assert student.json()["finalPrice"] == 800.00

    disability = requests.post(
        f"{RATING}/api/v1/rating/calculate", headers=auth,
        json={"ticketId": TEST_TICKETS[0], "benefitType": "DISABILITY"}, timeout=20,
    )
    assert disability.status_code == 200 and disability.json()["finalPrice"] == 0.00

    unknown_benefit = requests.post(
        f"{RATING}/api/v1/rating/calculate", headers=auth,
        json={"ticketId": TEST_TICKETS[0], "benefitType": "UNKNOWN"}, timeout=20,
    )
    assert unknown_benefit.status_code == 200 and unknown_benefit.json()["benefitTypeCoefficient"] == 1.0

    carriage_rate = requests.post(
        f"{RATING}/api/v1/rating/calculate", headers=auth,
        json={"ticketId": TEST_TICKETS[3]}, timeout=20,
    )
    assert carriage_rate.status_code == 200
    assert carriage_rate.json()["ratePlanId"] == 2
    assert carriage_rate.json()["finalPrice"] == 1500.00

    bulk = requests.post(
        f"{RATING}/api/v1/rating/calculate/bulk", headers=auth,
        json={"items": [
            {"ticketId": TEST_TICKETS[0], "benefitType": "STUDENT"},
            {"ticketId": TEST_TICKETS[2], "benefitType": "STUDENT"},
            {"ticketId": TEST_TICKETS[3]},
        ]}, timeout=20,
    )
    assert bulk.status_code == 200, bulk.text
    assert [item["ticketId"] for item in bulk.json()["items"]] == TEST_TICKETS[0:1] + TEST_TICKETS[2:3] + TEST_TICKETS[3:4]
    assert [item["finalPrice"] for item in bulk.json()["items"]] == [500.00, 800.00, 1500.00]
    assert bulk.json()["totalPrice"] == 2800.00
    assert bulk.json()["currency"] == "EUR"

    missing_id = str(uuid.uuid4())
    assert requests.post(
        f"{RATING}/api/v1/rating/calculate", headers=auth,
        json={"ticketId": missing_id}, timeout=20,
    ).status_code == 404
    assert requests.post(
        f"{RATING}/api/v1/rating/calculate", headers=auth,
        json={"ticketId": "not-a-uuid"}, timeout=20,
    ).status_code == 400
    assert requests.post(
        f"{RATING}/api/v1/rating/calculate", headers=auth, json={}, timeout=20,
    ).status_code == 400
    assert requests.post(
        f"{RATING}/api/v1/rating/calculate", headers=auth,
        json={"ticketId": UNMAPPED_TEST_TICKET}, timeout=20,
    ).status_code == 409

    assert requests.post(
        f"{RATING}/api/v1/rating/calculate/bulk", headers=auth, json={"items": []}, timeout=20,
    ).status_code == 400
    assert requests.post(
        f"{RATING}/api/v1/rating/calculate/bulk", headers=auth,
        json={"items": [{"ticketId": TEST_TICKETS[0]}, {"ticketId": TEST_TICKETS[0]}]}, timeout=20,
    ).status_code == 400
    assert requests.post(
        f"{RATING}/api/v1/rating/calculate/bulk", headers=auth,
        json={"items": [{"ticketId": TEST_TICKETS[0]}, {"ticketId": missing_id}]}, timeout=20,
    ).status_code == 404
    assert requests.post(
        f"{RATING}/api/v1/rating/calculate/bulk", headers=auth,
        json={"items": [{"ticketId": TEST_TICKETS[0]} for _ in range(101)]}, timeout=20,
    ).status_code == 400
    assert requests.post(
        f"{RATING}/api/v1/rating/calculate", json={"ticketId": TEST_TICKETS[0]}, timeout=20,
    ).status_code == 401
    with temporary_user(["rb:clientsSrv:baseUse"]) as no_rating_role:
        assert requests.post(
            f"{RATING}/api/v1/rating/calculate", headers=no_rating_role["headers"],
            json={"ticketId": TEST_TICKETS[0]}, timeout=20,
        ).status_code == 403
        assert requests.get(f"{RATING}/api/v1/rating/plans", headers=no_rating_role["headers"], timeout=20).status_code == 403


def test_rating_rate_plan_management_and_history(rating_migrator_db_config):
    with temporary_user(["rb:ratingSrv:baseUse", "rb:ratingSrv:admin"]) as admin:
        headers = admin["headers"]
        plans_url = f"{RATING}/api/v1/rating/plans"
        payload = {
            "name": "Integration tariff",
            "basePrice": 321.45,
            "ticketTypePricing": {"ECONOMY": 1, "BUSINESS": 1.25},
            "benefitTypePricing": {"STUDENT": 0.75},
        }
        created = requests.post(plans_url, headers=headers, json=payload, timeout=20)
        assert created.status_code == 200, created.text
        plan = created.json()
        plan_id = plan["ratePlanId"]
        assert plan["versionNumber"] == 1
        assert plan["basePrice"] == 321.45
        assert requests.get(plans_url, headers=headers, timeout=20).status_code == 200
        assert requests.get(f"{plans_url}/{plan_id}", headers=headers, timeout=20).json()["name"] == payload["name"]
        assert requests.get(f"{plans_url}/999999", headers=headers, timeout=20).status_code == 404

        assert requests.post(plans_url, headers=headers, json={**payload, "basePrice": -1}, timeout=20).status_code == 400
        assert requests.post(plans_url, headers=headers, json={**payload, "basePrice": 10000000000}, timeout=20).status_code == 400
        assert requests.post(plans_url, headers=headers, json={**payload, "ticketTypePricing": {"ECONOMY": -1}}, timeout=20).status_code == 400
        assert requests.post(plans_url, headers=headers, json={**payload, "ticketTypePricing": {"ECONOMY": 1000001}}, timeout=20).status_code == 400
        assert requests.post(plans_url, headers=headers, json={**payload, "ticketTypePricing": []}, timeout=20).status_code == 400
        assert requests.post(plans_url, headers=headers, json={**payload, "name": ""}, timeout=20).status_code == 400

        carriage_url = f"{RATING}/api/v1/rating/carriages/900001/plan"
        assigned = requests.put(carriage_url, headers=headers, json={"ratePlanId": plan_id}, timeout=20)
        assert assigned.status_code == 200, assigned.text
        assert assigned.json()["ratePlanId"] == plan_id
        assert requests.get(carriage_url, headers=headers, timeout=20).json()["ratePlanId"] == plan_id
        assert requests.put(carriage_url, headers=headers, json={"ratePlanId": 999999}, timeout=20).status_code == 404
        assert requests.get(f"{RATING}/api/v1/rating/carriages/900002/plan", headers=headers, timeout=20).status_code == 404

        updated_payload = {**payload, "basePrice": 400.00}
        updated = requests.put(f"{plans_url}/{plan_id}", headers=headers, json=updated_payload, timeout=20)
        assert updated.status_code == 200, updated.text
        assert updated.json()["versionNumber"] == 2
        assert updated.json()["basePrice"] == 400.00
        versions = requests.get(f"{plans_url}/{plan_id}/versions", headers=headers, timeout=20)
        assert versions.status_code == 200 and len(versions.json()) == 1
        assert versions.json()[0]["versionNumber"] == 1
        assert versions.json()[0]["basePrice"] == 321.45
        assert versions.json()[0]["changedBy"] == jwt_subject(headers)
        assert versions.json()[0]["createdAt"] and versions.json()[0]["updatedAt"] and versions.json()[0]["changedAt"]

        assert requests.delete(f"{plans_url}/{plan_id}", headers=headers, timeout=20).status_code == 409
        unused = requests.post(plans_url, headers=headers, json={**payload, "name": "Unused tariff"}, timeout=20)
        assert unused.status_code == 200, unused.text
        assert requests.delete(f"{plans_url}/{unused.json()['ratePlanId']}", headers=headers, timeout=20).status_code == 204
        assert requests.delete(f"{plans_url}/999999", headers=headers, timeout=20).status_code == 404
        assert requests.get(f"{RATING}/api/v1/rating/currencies", timeout=20).status_code == 200
        assert requests.put(carriage_url, headers=headers, json={"ratePlanId": 1}, timeout=20).status_code == 200
        with db(rating_migrator_db_config) as connection:
            connection.execute("delete from rate_plan_versions where rtpl_id = %s", (plan_id,))
            connection.execute("delete from rate_plan where rtpl_id = %s", (plan_id,))
    assert requests.get(f"{RATING}/api/v1/rating/plans", timeout=20).status_code == 401


def test_rating_default_currency_constraint(rating_migrator_db_config):
    with pytest.raises(psycopg.errors.UniqueViolation):
        with db(rating_migrator_db_config) as connection:
            connection.execute(
                "insert into currencies (code, name, symbol, minor_units, is_default) values (%s, %s, %s, %s, true)",
                ("XXX", "Duplicate default", "X", 2),
            )


def test_rating_rounding_and_missing_coefficients():
    with temporary_user(["rb:ratingSrv:baseUse", "rb:ratingSrv:admin"]) as admin:
        headers = admin["headers"]
        plans_url = f"{RATING}/api/v1/rating/plans"
        carriage_url = f"{RATING}/api/v1/rating/carriages/25/plan"
        first_plan = requests.post(
            plans_url, headers=headers,
            json={
                "name": "Rounding test tariff",
                "basePrice": 321.45,
                "ticketTypePricing": {"BUSINESS": 1.25},
                "benefitTypePricing": {"STUDENT": 0.75},
            }, timeout=20,
        )
        assert first_plan.status_code == 200, first_plan.text
        first_id = first_plan.json()["ratePlanId"]
        second_plan = requests.post(
            plans_url, headers=headers,
            json={
                "name": "Default coefficients tariff",
                "basePrice": 321.45,
                "ticketTypePricing": {},
                "benefitTypePricing": {},
            }, timeout=20,
        )
        assert second_plan.status_code == 200, second_plan.text
        second_id = second_plan.json()["ratePlanId"]
        try:
            assert requests.put(carriage_url, headers=headers, json={"ratePlanId": first_id}, timeout=20).status_code == 200
            rounded = requests.post(
                f"{RATING}/api/v1/rating/calculate", headers=headers,
                json={"ticketId": TEST_TICKETS[2], "benefitType": "STUDENT"}, timeout=20,
            )
            assert rounded.status_code == 200, rounded.text
            assert rounded.json()["finalPrice"] == 301.36

            assert requests.put(carriage_url, headers=headers, json={"ratePlanId": second_id}, timeout=20).status_code == 200
            defaults = requests.post(
                f"{RATING}/api/v1/rating/calculate", headers=headers,
                json={"ticketId": TEST_TICKETS[2], "benefitType": "STUDENT"}, timeout=20,
            )
            assert defaults.status_code == 200, defaults.text
            assert defaults.json()["ticketTypeCoefficient"] == 1.0
            assert defaults.json()["benefitTypeCoefficient"] == 1.0
            assert defaults.json()["finalPrice"] == 321.45
        finally:
            requests.put(carriage_url, headers=headers, json={"ratePlanId": 1}, timeout=20)
            requests.delete(f"{plans_url}/{first_id}", headers=headers, timeout=20)
            requests.delete(f"{plans_url}/{second_id}", headers=headers, timeout=20)


def test_orders_purchase_saga_success_refund_and_expiry_compensation(auth, orders_db_config, payments_db_config, payments_migrator_db_config, booking_db_config, booking_migrator_db_config, templator_db_config, notification_db_config):
    reset_fixture_tickets(booking_migrator_db_config)
    profile = requests.post(f"{CLIENT}/api/v1/clients/me", headers=auth, timeout=20)
    assert profile.status_code in (201, 409), profile.text
    passenger = create_passenger(auth)
    ticket_ids = free_tickets(auth, count=4)
    assert len(ticket_ids) == 4
    cart_url = f"{CLIENT}/api/v1/clients/me/cart"
    cart_item_ids = []
    order_ids = []

    def create_order(ticket_list):
        selected_cart_items = []
        for ticket_id in ticket_list:
            added = requests.post(f"{cart_url}/items", headers=auth,
                json={"ticketId": ticket_id, "passengerId": passenger["id"]}, timeout=20)
            assert added.status_code == 201, added.text
            cart_item_id = added.json()["cartItemId"]
            cart_item_ids.append(cart_item_id)
            selected_cart_items.append(cart_item_id)
        key = str(uuid.uuid4())
        payload = {"cartItemIds": selected_cart_items}
        order_headers = {**auth, "Idempotency-Key": key}
        response = None
        for attempt in range(5):
            response = requests.post(f"{ORDERS}/api/v1/orders", headers=order_headers,
                json=payload, timeout=60)
            if response.status_code != 503 or attempt == 4:
                break
            time.sleep(2 ** attempt)
        assert response.status_code == 201, response.text
        order_id = response.json()["orderId"]
        order_ids.append(order_id)
        order_view = requests.get(f"{ORDERS}/api/v1/orders/{order_id}", headers=auth, timeout=20)
        assert order_view.status_code == 200, order_view.text
        assert len(order_view.json()["items"]) == len(ticket_list)
        assert {item["ticketId"] for item in order_view.json()["items"]} == set(ticket_list)
        assert all("documentData" not in item and "passenger" not in item for item in order_view.json()["items"])
        listing = requests.get(f"{ORDERS}/api/v1/orders?page=0&size=100", headers=auth, timeout=20)
        assert listing.status_code == 200, listing.text
        assert any(item["orderId"] == order_id for item in listing.json()["orders"])
        repeated = requests.post(f"{ORDERS}/api/v1/orders", headers={**auth, "Idempotency-Key": key},
            json=payload, timeout=60)
        assert repeated.status_code == 201 and repeated.json()["orderId"] == order_id
        mismatch = requests.post(f"{ORDERS}/api/v1/orders", headers={**auth, "Idempotency-Key": key},
            json={"cartItemIds": [str(uuid.uuid4())]}, timeout=20)
        assert mismatch.status_code == 409
        return order_id, selected_cart_items

    def wait_for_payment_session(order_id, timeout=240):
        deadline = time.time() + timeout
        while time.time() < deadline:
            with db(orders_db_config) as connection:
                order = connection.execute("select status, workflow_id from orders where order_id = %s", (order_id,)).fetchone()
            with db(payments_db_config) as connection:
                session = connection.execute("select payment_session_id, status from payment_sessions where order_id = %s", (order_id,)).fetchone()
            if session:
                return session[0], session[1], order
            if order and order[0] in ("FAILED", "CANCELLING"):
                pytest.fail(f"Purchase Saga failed before creating a payment session: {order}")
            time.sleep(0.25)
        pytest.fail(f"Payment session was not created for order {order_id}")

    def wait_for_order_status(order_id, expected, timeout=240):
        deadline = time.time() + timeout
        while time.time() < deadline:
            with db(orders_db_config) as connection:
                row = connection.execute("select status, workflow_id from orders where order_id = %s", (order_id,)).fetchone()
            reached = row and (row[0] == expected or (expected == "BOOKING_SUCCESS" and row[0] == "SUCCESS"))
            if reached and row[1]:
                return row
            if row and row[0] == "FAILED" and expected != "FAILED":
                pytest.fail(f"Order entered FAILED unexpectedly: {row}")
            time.sleep(0.25)
        pytest.fail(f"Order {order_id} did not reach {expected}")

    def wait_for_workflow_status(workflow_id, expected, timeout=120):
        deadline = time.time() + timeout
        while time.time() < deadline:
            response = requests.get(f"{CONDUCTOR}/api/workflow/{workflow_id}", timeout=20)
            if response.status_code == 200 and response.json().get("status") == expected:
                return response.json()
            time.sleep(0.5)
        pytest.fail(f"Conductor workflow {workflow_id} did not reach {expected}")

    def wait_for_fulfillment_completed(order_id, timeout=360):
        deadline = time.time() + timeout
        while time.time() < deadline:
            with db(orders_db_config) as connection:
                row = connection.execute(
                    "select status, fulfillment_status, fulfillment_workflow_id from orders where order_id=%s",
                    (order_id,),
                ).fetchone()
            if row and row[1] == "FAILED":
                pytest.fail(f"Ticket fulfillment failed for order {order_id}: {row}")
            if row and row[0] == "SUCCESS" and row[1] == "COMPLETED" and row[2]:
                wait_for_workflow_status(row[2], "COMPLETED", timeout=max(30, deadline - time.time()))
                return row[2]
            time.sleep(0.5)
        pytest.fail(f"Order {order_id} did not complete ticket fulfillment")

    def wait_for_mailpit_message(order_id, recipient, timeout=180):
        deadline = time.time() + timeout
        message = None
        while time.time() < deadline:
            response = requests.get(
                f"{MAILPIT_API}/api/v1/search", params={"query": str(order_id)}, timeout=10,
            )
            assert response.status_code == 200, response.text
            search_result = response.json()
            messages = search_result.get("messages") or search_result.get("Messages") or []
            for summary in messages:
                message_id = summary.get("ID") or summary.get("id")
                if not message_id:
                    continue
                details_response = requests.get(f"{MAILPIT_API}/api/v1/message/{message_id}", timeout=10)
                if details_response.status_code != 200:
                    continue
                details = details_response.json()
                subject = details.get("Subject") or details.get("subject") or ""
                recipients = details.get("To") or details.get("to") or []
                addresses = {
                    (item.get("Address") or item.get("address") or "").lower()
                    for item in recipients if isinstance(item, dict)
                }
                if str(order_id) in subject and recipient.lower() in addresses:
                    return details
            time.sleep(0.5)
        pytest.fail(f"Mailpit did not receive the order email for {order_id}")

    async def republish_duplicate(subject, durable, raw_payload):
        connection = await nats.connect(NATS)
        try:
            jetstream = connection.jetstream()
            published = await jetstream.publish(
                subject, raw_payload.encode(), headers={"Nats-Msg-Id": f"integration-duplicate-{uuid.uuid4()}"},
            )
            deadline = time.time() + 30
            while time.time() < deadline:
                info = await jetstream.consumer_info("RAILWAY_EVENTS", durable)
                if info.ack_floor.stream_seq >= published.seq and info.num_ack_pending == 0:
                    return
                await asyncio.sleep(0.25)
            pytest.fail(f"NATS consumer {durable} did not acknowledge the duplicate event")
        finally:
            await connection.drain()

    try:
        successful_order, _ = create_order(ticket_ids[:2])
        session_id, session_status, _ = wait_for_payment_session(successful_order)
        assert session_status == "OPEN"
        session_view = requests.get(f"{PAYMENTS}/api/v1/payments/sessions/by-order/{successful_order}", headers=auth, timeout=20)
        assert session_view.status_code == 200, session_view.text
        assert session_view.json()["paymentSessionId"] == str(session_id)
        with temporary_user(["rb:paymentsSrv:baseUse"]) as other:
            assert requests.get(f"{PAYMENTS}/api/v1/payments/sessions/by-order/{successful_order}", headers=other["headers"], timeout=20).status_code == 404
        paid = requests.post(f"{PAYMENTS}/api/v1/payments/sessions/{session_id}/attempts",
            headers={**auth, "Idempotency-Key": f"saga-success-{uuid.uuid4()}"},
            json={"outcome": "SUCCESS"}, timeout=30)
        assert paid.status_code == 200, paid.text
        success_row = wait_for_order_status(successful_order, "BOOKING_SUCCESS")
        assert success_row[1]
        with db(orders_db_config) as connection:
            assert connection.execute("select count(*) from outbox_messages where event_id=%s", (successful_order,)).fetchone()[0] == 1
            assert connection.execute("select client_snapshot->>'keycloakSubject' from orders where order_id=%s", (successful_order,)).fetchone()[0] == jwt_subject(auth)
            assert connection.execute("select notification_email from orders where order_id=%s", (successful_order,)).fetchone()[0] == jwt_claim(auth, "email")
            assert connection.execute("select count(*) from order_items where order_id=%s", (successful_order,)).fetchone()[0] == 2
            assert connection.execute("select count(*) from order_passenger_snapshots where order_id=%s", (successful_order,)).fetchone()[0] == 1
            assert connection.execute("select count(*) from order_item_snapshots s join order_items i on i.order_item_id=s.order_item_id where i.order_id=%s", (successful_order,)).fetchone()[0] == 2
        order_response = requests.get(f"{ORDERS}/api/v1/orders/{successful_order}", headers=auth, timeout=20)
        assert order_response.status_code == 200
        assert order_response.json()["paymentSessionId"] == str(session_id)
        assert order_response.json()["status"] in ("BOOKING_SUCCESS", "SUCCESS")
        assert order_response.json()["fulfillmentStatus"] in ("PENDING", "GENERATING", "GENERATED", "DELIVERING", "COMPLETED")
        with db(payments_db_config) as connection:
            assert connection.execute("select status from payment_sessions where payment_session_id=%s", (session_id,)).fetchone()[0] == "PAID"
        assert requests.get(cart_url, headers=auth, timeout=20).json() == []
        with db(booking_db_config) as connection:
            states = connection.execute("select s.code from bookings b join booking_states s on s.booking_status_id=b.last_status_id where b.ticket_id::text = any(%s)", (ticket_ids[:2],)).fetchall()
        assert len(states) == 2 and all(state[0] == "BOOKED" for state in states)
        wait_for_workflow_status(success_row[1], "COMPLETED")
        fulfillment_workflow_id = wait_for_fulfillment_completed(successful_order)
        assert fulfillment_workflow_id

        with db(templator_db_config) as connection:
            document = connection.execute(
                "select document_id, file_name, content_type, ticket_count, content from ticket_documents where order_id=%s",
                (successful_order,),
            ).fetchone()
        assert document is not None
        assert document[1] == f"order-{successful_order}-tickets.pdf"
        assert document[2] == "application/pdf" and document[3] == 2
        assert bytes(document[4]).startswith(b"%PDF-")

        templator_document_url = f"{TOMCAT}/templator-service-v1.0.0/internal/api/v1/documents/{document[0]}"
        unauthorized_document = requests.get(templator_document_url, timeout=20)
        assert unauthorized_document.status_code == 401, unauthorized_document.text
        authorized_document = requests.get(
            templator_document_url,
            headers={"X-Fulfillment-Internal-Key": os.environ["TEMPLATOR_INTERNAL_API_KEY"]},
            timeout=20,
        )
        assert authorized_document.status_code == 200, authorized_document.text
        assert authorized_document.headers.get("Content-Type", "").startswith("application/pdf")
        assert authorized_document.content.startswith(b"%PDF-")

        with db(notification_db_config) as connection:
            deliveries = connection.execute(
                "select delivery_id, recipient, document_id, status, attempt_count from notification_deliveries where order_id=%s",
                (successful_order,),
            ).fetchall()
        assert len(deliveries) == 1
        assert deliveries[0][1] == jwt_claim(auth, "email")
        assert str(deliveries[0][2]) == str(document[0])
        assert deliveries[0][3] == "SENT" and deliveries[0][4] >= 1

        email = wait_for_mailpit_message(successful_order, jwt_claim(auth, "email"))
        assert email.get("MessageID") == f"<railbooking-order-{successful_order}@railbooking.local>"
        attachments = email.get("Attachments") or []
        pdf_attachments = [item for item in attachments if item.get("ContentType") == "application/pdf"]
        assert len(pdf_attachments) == 1
        attachment = pdf_attachments[0]
        mailpit_message_id = email.get("ID")
        part_id = attachment.get("PartID")
        assert mailpit_message_id and part_id
        attachment_response = requests.get(
            f"{MAILPIT_API}/api/v1/message/{mailpit_message_id}/part/{part_id}", timeout=20,
        )
        assert attachment_response.status_code == 200, attachment_response.text
        assert attachment_response.content.startswith(b"%PDF-")

        with db(templator_db_config) as connection:
            template_command = connection.execute(
                "select payload::text from inbox_messages where event_type='GenerateTicketDocuments' and payload->'payload'->>'orderId'=%s",
                (successful_order,),
            ).fetchone()
        with db(notification_db_config) as connection:
            notification_command = connection.execute(
                "select payload::text from inbox_messages where event_type='DeliverTicketDocuments' and payload->'payload'->>'orderId'=%s",
                (successful_order,),
            ).fetchone()
        assert template_command and notification_command
        asyncio.run(republish_duplicate("railway.orders.fulfillment.requested", "TEMPLATE_FULFILLMENT_REQUESTS", template_command[0]))
        asyncio.run(republish_duplicate("railway.orders.notification.delivery.requested", "NOTIFICATION_DELIVERY_REQUESTS", notification_command[0]))

        with db(templator_db_config) as connection:
            assert connection.execute("select count(*) from ticket_documents where order_id=%s", (successful_order,)).fetchone()[0] == 1
            assert connection.execute("select count(*) from inbox_messages where event_type='GenerateTicketDocuments' and payload->'payload'->>'orderId'=%s", (successful_order,)).fetchone()[0] == 1
        with db(notification_db_config) as connection:
            assert connection.execute("select count(*) from notification_deliveries where order_id=%s", (successful_order,)).fetchone()[0] == 1
            assert connection.execute("select count(*) from inbox_messages where event_type='DeliverTicketDocuments' and payload->'payload'->>'orderId'=%s", (successful_order,)).fetchone()[0] == 1
        with db(notification_db_config) as connection:
            assert connection.execute(
                "select status, attempt_count from notification_deliveries where order_id=%s",
                (successful_order,),
            ).fetchone() == ("SENT", deliveries[0][4])
        duplicate_search = requests.get(f"{MAILPIT_API}/api/v1/search", params={"query": str(successful_order)}, timeout=10)
        assert duplicate_search.status_code == 200, duplicate_search.text
        assert duplicate_search.json().get("messages_count") == 1

        committed_cancel = requests.post(f"{ORDERS}/internal/api/v1/orders/{successful_order}/start-cancellation",
            headers={"X-Conductor-Internal-Key": os.environ["ORDERS_CONDUCTOR_API_KEY"]},
            json={"reason": "TEST_AFTER_COMMIT"}, timeout=20)
        assert committed_cancel.status_code == 200 and committed_cancel.json()["compensationRequired"] is False
        completed_order = requests.get(f"{ORDERS}/api/v1/orders/{successful_order}", headers=auth, timeout=20)
        assert completed_order.status_code == 200
        assert completed_order.json()["status"] == "SUCCESS"
        assert completed_order.json()["fulfillmentStatus"] == "COMPLETED"

        refund_order, refund_cart_items = create_order([ticket_ids[2]])
        refund_session, refund_session_status, _ = wait_for_payment_session(refund_order)
        assert refund_session_status == "OPEN"
        with db(booking_migrator_db_config) as connection:
            connection.execute("update bookings set lock_expires_at=now()-interval '1 minute' where ticket_id=%s", (ticket_ids[2],))
        paid = requests.post(f"{PAYMENTS}/api/v1/payments/sessions/{refund_session}/attempts",
            headers={**auth, "Idempotency-Key": f"saga-refund-{uuid.uuid4()}"},
            json={"outcome": "SUCCESS"}, timeout=30)
        assert paid.status_code == 200, paid.text
        refund_row = wait_for_order_status(refund_order, "FAILED", timeout=360)
        assert refund_row[1]
        wait_for_workflow_status(refund_row[1], "FAILED")
        with db(payments_db_config) as connection:
            final_payment_status = connection.execute("select status from payment_sessions where payment_session_id=%s", (refund_session,)).fetchone()[0]
            refunds = connection.execute("select count(*) from payment_refunds r join payment_transactions t on t.payment_transaction_id=r.payment_transaction_id where t.payment_session_id=%s", (refund_session,)).fetchone()[0]
        assert final_payment_status == "REFUNDED" and refunds == 1
        with db(booking_db_config) as connection:
            state = connection.execute("select s.code from bookings b join booking_states s on s.booking_status_id=b.last_status_id where b.ticket_id=%s", (ticket_ids[2],)).fetchone()
        assert state and state[0] == "FREE"
        cart = requests.get(cart_url, headers=auth, timeout=20).json()
        assert any(item["cartItemId"] == refund_cart_items[0] for item in cart)

        expired_order, expired_cart_items = create_order([ticket_ids[3]])
        expired_session, expired_session_status, _ = wait_for_payment_session(expired_order)
        assert expired_session_status == "OPEN"
        with db(payments_migrator_db_config) as connection:
            connection.execute("update payment_sessions set created_at=now()-interval '25 minutes', expires_at=now()-interval '1 minute' where payment_session_id=%s", (expired_session,))
        expired_row = wait_for_order_status(expired_order, "FAILED", timeout=360)
        wait_for_workflow_status(expired_row[1], "FAILED")
        with db(payments_db_config) as connection:
            expired_payment_status = connection.execute("select status from payment_sessions where payment_session_id=%s", (expired_session,)).fetchone()[0]
        assert expired_payment_status == "CANCELLED"
        with db(booking_db_config) as connection:
            state = connection.execute("select s.code from bookings b join booking_states s on s.booking_status_id=b.last_status_id where b.ticket_id=%s", (ticket_ids[3],)).fetchone()
        assert state and state[0] == "FREE"
        cart = requests.get(cart_url, headers=auth, timeout=20).json()
        assert any(item["cartItemId"] == expired_cart_items[0] for item in cart)
    finally:
        for cart_item_id in cart_item_ids:
            requests.delete(f"{cart_url}/items/{cart_item_id}", headers=auth, timeout=20)
        with db(booking_migrator_db_config) as connection:
            free_state_id = connection.execute("select booking_status_id from booking_states where code='FREE'").fetchone()[0]
            if order_ids:
                connection.execute("delete from booking_histories where booking_order_id::text = any(%s)", (order_ids,))
            connection.execute("update bookings set last_status_id=%s, lock_expires_at=null where ticket_id::text = any(%s)", (free_state_id, ticket_ids))
        requests.delete(f"{CLIENT}/api/v1/clients/me/passengers/{passenger['id']}", headers=auth, timeout=20)


@pytest.mark.asyncio
async def test_payments_cancellation_tombstone_blocks_late_session_creation(auth, payments_db_config):
    nc = await nats.connect(NATS)
    js = nc.jetstream()
    subject = jwt_subject(auth)
    order_id = str(uuid.uuid4())
    workflow_id = str(uuid.uuid4())
    cancel_event_id = str(uuid.uuid4())
    create_event_id = str(uuid.uuid4())
    try:
        cancellation = {
            "eventId": cancel_event_id,
            "eventType": "CancelPaymentSession",
            "schemaVersion": 1,
            "occurredAt": datetime.now(timezone.utc).isoformat(),
            "correlationId": order_id,
            "workflowInstanceId": str(uuid.uuid4()),
            "payload": {"orderId": order_id, "taskRefName": "cancel_payment_session"},
        }
        await js.publish("railway.orders.payments.session.cancel.requested", json.dumps(cancellation).encode(),
                         headers={"Nats-Msg-Id": cancel_event_id})
        cancelled = await wait_for_result(js, "railway.payments.orders.cancellation.completed", cancel_event_id)
        assert cancelled["payload"]["success"] is True

        create = {
            "eventId": create_event_id,
            "eventType": "CreatePaymentSession",
            "schemaVersion": 1,
            "occurredAt": datetime.now(timezone.utc).isoformat(),
            "correlationId": order_id,
            "workflowInstanceId": workflow_id,
            "payload": {
                "orderId": order_id,
                "clientId": 900000,
                "clientSubject": subject,
                "amount": "25.50",
                "currencyCode": "EUR",
                "taskRefName": "create_payment_session",
                "paymentTaskRefName": "wait_for_payment",
            },
        }
        await js.publish("railway.orders.payments.session.requested", json.dumps(create).encode(),
                         headers={"Nats-Msg-Id": create_event_id})
        rejected = await wait_for_result(js, "railway.payments.orders.session.created", create_event_id)
        assert rejected["payload"]["success"] is False
        assert rejected["payload"]["reason"] == "ORDER_CANCELLED"
        with db(payments_db_config) as connection:
            assert connection.execute("select count(*) from payment_sessions where order_id=%s", (order_id,)).fetchone()[0] == 0
            control = connection.execute("select cancelled_at from payment_order_controls where order_id=%s", (order_id,)).fetchone()
        assert control and control[0] is not None
    finally:
        await nc.drain()


def test_orders_api_validation_and_unknown_order(auth):
    missing_key = requests.post(f"{ORDERS}/api/v1/orders", headers=auth, json={"cartItemIds": []}, timeout=20)
    assert missing_key.status_code == 400
    empty_cart = requests.post(f"{ORDERS}/api/v1/orders", headers={**auth, "Idempotency-Key": str(uuid.uuid4())},
        json={"cartItemIds": []}, timeout=20)
    assert empty_cart.status_code == 400
    oversized_cart = requests.post(f"{ORDERS}/api/v1/orders", headers={**auth, "Idempotency-Key": str(uuid.uuid4())},
        json={"cartItemIds": [str(uuid.uuid4()) for _ in range(101)]}, timeout=20)
    assert oversized_cart.status_code == 400
    unknown = requests.get(f"{ORDERS}/api/v1/orders/{uuid.uuid4()}", headers=auth, timeout=20)
    assert unknown.status_code == 404


@pytest.fixture
def catalog_records():
    records = {name: [] for name in ("depots", "trains", "carriages", "stations", "routes", "trips")}
    yield records
    def config(service):
        return {"host": os.getenv("POSTGRES_HOST", "postgres"), "port": int(os.getenv("POSTGRES_PORT", "5432")),
                "dbname": f"{service}db", "user": os.environ[f"{service.upper()}_DB_MIGRATOR_USER"],
                "password": os.environ[f"{service.upper()}_DB_MIGRATOR_PASSWORD"]}
    # Delete only identifiers created by this test, in reverse dependency order.
    with db(config("rating")) as connection:
        connection.execute("delete from carriage_rate_plan where carriage_id = any(%s)", (records["carriages"],))
    with db(config("tickets")) as connection:
        connection.execute("delete from tickets where trip_id = any(%s)", (records["trips"],))
    for service, tables in (("schedule", ("trips", "routes", "stations")), ("fleet", ("carriages", "trains", "depots"))):
        with db(config(service)) as connection:
            for table in tables:
                connection.execute(sql.SQL("delete from {} where id = any(%s)").format(sql.Identifier(table)), (records[table],))


def test_catalogs_inventory_and_station_search(auth, rating_migrator_db_config, catalog_records):
    fleet = f"{TOMCAT}/fleet-service-v1.0.0/api/v1/fleet"
    schedule = f"{TOMCAT}/schedule-service-v1.0.0/api/v1/schedule"
    roles = ["rb:fleetSrv:admin", "rb:scheduleSrv:admin", "rb:ticketsSrv:baseUse", "rb:ticketsSrv:admin", "rb:ratingSrv:baseUse", "rb:ratingSrv:admin"]
    with temporary_user(roles) as admin:
        headers = admin["headers"]
        def create(url, payload):
            response = requests.post(url, headers=headers, json=payload, timeout=20)
            assert response.status_code == 201, response.text
            value = response.json()
            catalog_records[url.rsplit("/", 1)[-1]].append(value["id"])
            return value

        depot = create(f"{fleet}/depots", {"name": "Integration depot", "city": "Москва"})
        train = create(f"{fleet}/trains", {"number": uuid.uuid4().hex[:20], "depotId": depot["id"]})
        carriage = create(f"{fleet}/carriages", {"trainId": train["id"], "number": 1, "seatCount": 3, "ticketTypeId": 1})
        origin = create(f"{schedule}/stations", {"name": "Integration origin", "city": "Москва"})
        destination = create(f"{schedule}/stations", {"name": "Integration destination", "city": "Тверь"})
        route = create(f"{schedule}/routes", {"name": "Integration route", "originId": origin["id"], "destinationId": destination["id"]})
        departure = (datetime.now(timezone.utc) + timedelta(days=10)).replace(hour=9, minute=0, second=0, microsecond=0)
        trip_payload = {"routeId": route["id"], "trainId": train["id"], "departure": departure.isoformat(), "arrival": (departure + timedelta(hours=2)).isoformat()}
        trip = create(f"{schedule}/trips", trip_payload)
        disposable = create(f"{schedule}/trips", {**trip_payload, "departure": (departure + timedelta(days=1)).isoformat(), "arrival": (departure + timedelta(days=1, hours=2)).isoformat()})
        assert requests.delete(f"{schedule}/trips/{disposable['id']}", headers=headers, timeout=20).status_code == 204
        assert requests.get(f"{schedule}/trips/{disposable['id']}", headers=headers, timeout=20).status_code == 404
        unused_depot = create(f"{fleet}/depots", {"name": "Unused", "city": "Москва"})
        assert requests.delete(f"{fleet}/depots/{unused_depot['id']}", headers=headers, timeout=20).status_code == 204

        assert requests.post(f"{schedule}/trips", headers=headers, json=trip_payload, timeout=20).status_code == 409
        assert requests.post(f"{schedule}/trips", headers=headers, json={**trip_payload, "arrival": departure.isoformat()}, timeout=20).status_code == 400
        assert requests.post(f"{schedule}/routes", headers=headers, json={"name": "Invalid", "originId": origin["id"], "destinationId": origin["id"]}, timeout=20).status_code == 400
        assert requests.post(f"{fleet}/carriages", headers=headers, json={"trainId": train["id"], "number": 2, "seatCount": 201, "ticketTypeId": 1}, timeout=20).status_code == 400
        assert requests.delete(f"{fleet}/depots/{depot['id']}", headers=headers, timeout=20).status_code == 409
        assert requests.put(f"{schedule}/routes/{route['id']}", headers=headers, json={"name": "Changed", "originId": destination["id"], "destinationId": origin["id"]}, timeout=20).status_code == 409
        assert requests.put(f"{fleet}/depots/{depot['id']}", headers=headers, json={"name": "Renamed", "city": "Тверь"}, timeout=20).json()["name"] == "Renamed"
        assert requests.post(f"{fleet}/depots", headers=auth, json={"name": "Forbidden", "city": "Москва"}, timeout=20).status_code == 403
        assert requests.get(f"{schedule}/stations", timeout=20).status_code == 401
        publish_url = f"{TICKETS}/api/v1/tickets/trips/{trip['id']}/publish"
        assert requests.post(publish_url, headers=auth, timeout=20).status_code == 403
        assert requests.post(publish_url, headers=headers, timeout=20).status_code == 409
        assert requests.put(f"{schedule}/trips/{trip['id']}", headers=headers, json=trip_payload, timeout=20).status_code == 200
        frozen = requests.post(f"{schedule}/trips/{trip['id']}/publish", headers=headers, timeout=20)
        assert frozen.status_code == 200 and frozen.json()["status"] == "PUBLISHED", frozen.text
        assert requests.put(f"{schedule}/trips/{trip['id']}", headers=headers, json=trip_payload, timeout=20).status_code == 409
        assert requests.delete(f"{schedule}/trips/{trip['id']}", headers=headers, timeout=20).status_code == 409
        published = requests.post(publish_url, headers=headers, timeout=20)
        assert published.status_code == 200, published.text
        tickets = published.json()
        assert len(tickets) == 3
        assert [item["carriageSeatId"] for item in tickets] == [1, 2, 3]
        assert all(item["carriageId"] == carriage["id"] for item in tickets)
        repeated = requests.post(publish_url, headers=headers, timeout=20)
        assert {t["ticketId"] for t in repeated.json()} == {t["ticketId"] for t in tickets}
        search_url = f"{TICKETS}/api/v1/tickets/search"
        params = {"originId": origin["id"], "destinationId": destination["id"], "date": departure.date().isoformat()}
        found = requests.get(search_url, params=params, headers=auth, timeout=20)
        assert found.status_code == 200, found.text
        assert found.json()[0]["trip"]["id"] == trip["id"]
        assert len(found.json()[0]["tickets"]) == 3
        assert requests.get(search_url, params={**params, "date": "invalid"}, headers=auth, timeout=20).status_code == 400
        assert requests.get(search_url, params={**params, "originId": destination["id"], "destinationId": origin["id"]}, headers=auth, timeout=20).json() == []
        available = requests.post(f"{BOOKING}/api/v1/bookings/availability-checks/batch", headers=auth, json={"ticketIds": [t["ticketId"] for t in tickets]}, timeout=20)
        assert available.status_code == 200 and all(t["available"] for t in available.json()["results"])
        assigned = requests.put(f"{RATING}/api/v1/rating/carriages/{carriage['id']}/plan", headers=headers, json={"ratePlanId": 1}, timeout=20)
        assert assigned.status_code == 200, assigned.text
        rated = requests.post(f"{RATING}/api/v1/rating/calculate", headers=auth, json={"ticketId": tickets[0]["ticketId"]}, timeout=20)
        assert rated.status_code == 200 and rated.json()["finalPrice"] == 1000, rated.text
        # Fixture teardown removes published test records through migrator accounts.
        with db(rating_migrator_db_config) as connection:
            connection.execute("delete from carriage_rate_plan where carriage_id=%s", (carriage["id"],))
