#!/usr/bin/env python3
"""Validate contracts shared by NATS, Conductor and the fulfillment services."""

from __future__ import annotations

import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def read_json(path: Path) -> dict:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except Exception as exc:
        raise AssertionError(f"Invalid JSON in {path.relative_to(ROOT)}: {exc}") from exc


def require(condition: bool, message: str) -> None:
    if not condition:
        raise AssertionError(message)


def walk(value):
    if isinstance(value, dict):
        yield value
        for nested in value.values():
            yield from walk(nested)
    elif isinstance(value, list):
        for nested in value:
            yield from walk(nested)


def event_subject(queue_uri: str, prefix: str) -> str:
    return f"{prefix}{queue_uri}"


def stream_name(subject: str) -> str:
    return subject.replace(".", "_").replace("*", "ANY").replace(">", "ALL").upper()


def validate_stream_topology() -> set[str]:
    stream_path = ROOT / "Docker/nats/streams/railway-events.json"
    shared = read_json(stream_path)
    require(shared.get("name") == "RAILWAY_EVENTS", "Unexpected shared NATS stream name")
    shared_subjects = set(shared.get("subjects", []))
    require(len(shared_subjects) == len(shared.get("subjects", [])), "RAILWAY_EVENTS contains duplicate subjects")

    properties = (ROOT / "Docker/Conductor/conductor.properties").read_text(encoding="utf-8")
    prefix_match = re.search(r"^conductor\.event-queues\.jsm\.listenerQueuePrefix=(.+)$", properties, re.M)
    durable_match = re.search(r"^conductor\.event-queues\.jsm\.durableName=(.+)$", properties, re.M)
    require(prefix_match is not None, "Conductor JSM listenerQueuePrefix is missing")
    require(durable_match is not None, "Conductor JSM durableName is missing")
    prefix = prefix_match.group(1).strip()
    durable = durable_match.group(1).strip()
    require(bool(prefix), "Conductor JSM listenerQueuePrefix is empty")

    expected_streams = set()
    event_files = sorted((ROOT / "Docker/Conductor/events").glob("*.json"))
    require(bool(event_files), "No Conductor event handlers found")
    for path in event_files:
        handler = read_json(path)
        queue = handler.get("event", "")
        require(queue.startswith("jsm:"), f"{path.name}: event must use the JSM provider")
        subject = event_subject(queue.removeprefix("jsm:"), prefix)
        expected_stream = stream_name(subject)
        expected_streams.add(expected_stream)
        require(subject not in shared_subjects,
                f"{path.name}: {subject} must not be in RAILWAY_EVENTS; Conductor owns its dedicated stream")

        actions = handler.get("actions", [])
        complete_actions = [item.get("complete_task", {}) for item in actions if item.get("action") == "complete_task"]
        require(bool(complete_actions), f"{path.name}: no complete_task action")
        for action in complete_actions:
            require(action.get("workflowId") == "${workflowId}", f"{path.name}: workflowId mapping is incorrect")
            require(action.get("taskRefName") == "${taskRefName}", f"{path.name}: taskRefName mapping is incorrect")

    wait_script = (ROOT / "Docker/nats/provisioner/wait-conductor.sh").read_text(encoding="utf-8")
    block = re.search(r"streams=\"(.*?)\"", wait_script, re.S)
    require(block is not None, "wait-conductor.sh does not define the expected streams block")
    configured_streams = set(re.findall(r"RAILWAY_[A-Z0-9_]+", block.group(1)))
    require(configured_streams == expected_streams,
            "wait-conductor.sh streams differ from registered event handlers: "
            f"missing={sorted(expected_streams - configured_streams)}, "
            f"extra={sorted(configured_streams - expected_streams)}")
    require(f'consumer info "$stream" {durable}' in wait_script,
            f"wait-conductor.sh must wait for durable consumer {durable}")
    return shared_subjects


def validate_workflow_commands(shared_subjects: set[str]) -> None:
    dedicated_stream = read_json(ROOT / "Docker/nats/streams/railway-orders-booking-requested.json")
    streams = {"RAILWAY_EVENTS": shared_subjects, dedicated_stream["name"]: set(dedicated_stream["subjects"])}

    consumers = {}
    for path in sorted((ROOT / "Docker/nats/consumers").glob("*.json")):
        consumer = read_json(path)
        durable = consumer.get("durable_name")
        subject = consumer.get("filter_subject")
        require(durable and subject, f"{path.name}: durable_name/filter_subject is required")
        stream = "RAILWAY_ORDERS_BOOKING_REQUESTED" if path.name == "booking-requests.json" else "RAILWAY_EVENTS"
        consumers[durable] = (subject, stream)
        require(subject in streams[stream], f"{path.name}: {subject} is absent from {stream}")
        require(consumer.get("ack_policy") == "explicit", f"{path.name}: expected explicit ack policy")
        if durable in {"TEMPLATE_FULFILLMENT_REQUESTS", "NOTIFICATION_DELIVERY_REQUESTS"}:
            require(consumer.get("ack_wait", 0) >= 300_000_000_000,
                    f"{path.name}: fulfillment ack_wait must be at least 300 seconds")

    provisioner = (ROOT / "Docker/nats/provisioner/provision.sh").read_text(encoding="utf-8")
    require("*/booking-requests.json)" in provisioner and "stream=RAILWAY_ORDERS_BOOKING_REQUESTED" in provisioner,
            "NATS provisioner mapping for Booking requests is missing")
    require("*)\n      stream=RAILWAY_EVENTS" in provisioner,
            "NATS provisioner must attach the other service consumers to RAILWAY_EVENTS")

    bound = set()
    for path in (ROOT / "Backend").glob("*/src/main/java/**/*.java"):
        source = path.read_text(encoding="utf-8")
        bound.update(re.findall(r'PullSubscribeOptions\.bind\("([^"]+)",\s*"([^"]+)"\)', source))
    booking_source = (ROOT / "Backend/Booking/src/main/java/com/fuzis/railbooking/booking/service/NatsInboxListener.java").read_text(encoding="utf-8")
    booking_config = (ROOT / "Backend/Booking/src/main/resources/application.yml").read_text(encoding="utf-8")
    for durable, (subject, stream) in consumers.items():
        if durable in {"TEMPLATE_FULFILLMENT_REQUESTS", "NOTIFICATION_DELIVERY_REQUESTS"}:
            require("interval '240 seconds'" in (
                ROOT / ("Backend/Templator/src/main/java/com/fuzis/railbooking/templator/repository/TemplateInboxRepository.java"
                        if durable == "TEMPLATE_FULFILLMENT_REQUESTS"
                        else "Backend/Notification/src/main/java/com/fuzis/railbooking/notification/repository/NotificationInboxRepository.java")
            ).read_text(encoding="utf-8"), f"{durable}: processing lock must be longer than an individual SMTP/PDF operation")
        if (stream, durable) in bound:
            continue
        property_name = durable.lower().replace("_", "-")
        booking_binding = (
            stream in {"RAILWAY_EVENTS", "RAILWAY_ORDERS_BOOKING_REQUESTED"}
            and durable in booking_config
            and f"booking.nats.consumers.{property_name}" in booking_source
        )
        require(booking_binding or durable == "REFUND_RESULTS",
                f"Consumer {durable} ({stream}) has no matching Java durable binding/configuration")

    for path in sorted((ROOT / "Docker/Conductor/workflows").glob("*.json")):
        workflow = read_json(path)
        for node in walk(workflow):
            if node.get("type") != "EVENT":
                continue
            sink = node.get("sink", "")
            require(sink.startswith("jsm:"), f"{path.name}: EVENT task sink must use jsm:")
            subject = "railway." + sink.removeprefix("jsm:")
            matches = [(durable, values) for durable, values in consumers.items() if values[0] == subject]
            require(bool(matches), f"{path.name}: no durable service consumer handles {subject}")
            _, (_, stream) = matches[0]
            require(subject in streams[stream], f"{path.name}: {subject} is not provisioned in {stream}")


def validate_fulfillment_publishers() -> None:
    cases = [
        (
            "template-fulfillment-completed.json",
            "Backend/Templator/src/main/java/com/fuzis/railbooking/templator/service/TemplateNatsWorker.java",
            "railway.template.orders.fulfillment.completed",
            "TemplateFulfillmentCompleted",
        ),
        (
            "notification-delivery-completed.json",
            "Backend/Notification/src/main/java/com/fuzis/railbooking/notification/service/NotificationResultOutbox.java",
            "railway.notification.orders.delivery.completed",
            "NotificationDeliveryCompleted",
        ),
    ]
    for handler_name, source_name, subject, event_type in cases:
        handler = read_json(ROOT / "Docker/Conductor/events" / handler_name)
        source = (ROOT / source_name).read_text(encoding="utf-8")
        require(f'"{subject}"' in source, f"{source_name}: publisher subject does not match {handler_name}")
        require(event_type in source, f"{source_name}: publisher eventType does not match {handler_name}")
        require(f"{event_type}" in handler.get("condition", ""), f"{handler_name}: event condition mismatch")


def validate_internal_document_api() -> None:
    filter_source = (ROOT / "Backend/Templator/src/main/java/com/fuzis/railbooking/templator/config/InternalApiKeyFilter.java").read_text(encoding="utf-8")
    templator_yml = (ROOT / "Backend/Templator/src/main/resources/application.yml").read_text(encoding="utf-8")
    notification_yml = (ROOT / "Backend/Notification/src/main/resources/application.yml").read_text(encoding="utf-8")
    notification_http = (ROOT / "Backend/Notification/src/main/java/com/fuzis/railbooking/notification/config/HttpConfiguration.java").read_text(encoding="utf-8")
    compose = (ROOT / "docker-compose.yml").read_text(encoding="utf-8")
    tests_compose = (ROOT / "docker-compose-tests.yml").read_text(encoding="utf-8")
    for name, content in [
        ("Templator filter", filter_source),
        ("Templator config", templator_yml),
        ("Notification config", notification_yml),
        ("Notification HTTP client", notification_http),
        ("Tomcat Compose", compose),
        ("Test Compose", tests_compose),
    ]:
        require("X-Fulfillment-Internal-Key" in content or "TEMPLATOR_INTERNAL_API_KEY" in content,
                f"{name}: fulfillment API secret contract is missing")
    require("TEMPLATOR_INTERNAL_API_KEY" in compose and "TEMPLATOR_INTERNAL_API_KEY" in tests_compose,
            "TEMPLATOR_INTERNAL_API_KEY must reach Tomcat and integration tests")
    require("TEMPLATOR_INTERNAL_API_KEY" in templator_yml and "TEMPLATOR_INTERNAL_API_KEY" in notification_yml,
            "Both services must read the same Templator API key setting")
    for rel, expected in [
        ("Backend/Templator/src/main/java/com/fuzis/railbooking/templator/config/InternalApiKeyFilter.java", "X-Fulfillment-Internal-Key"),
        ("Testing/tests/test_integration.py", "unauthorized_document.status_code == 401"),
        ("Testing/tests/test_integration.py", "authorized_document.status_code == 200"),
    ]:
        require(expected in (ROOT / rel).read_text(encoding="utf-8"), f"{rel}: missing internal PDF API access check")

    migrator = (ROOT / "Docker/liquibase/migrate.sh").read_text(encoding="utf-8")
    require('run_backend "templator" "templatorsdb" "templator/changelog.yaml"' in migrator,
            "Templator Liquibase migration is not part of the startup chain")
    require('run_backend "notification" "notificationdb" "notification/changelog.yaml"' in migrator,
            "Notification Liquibase migration is not part of the startup chain")
    for rel in ["Database/templator/changelog.yaml", "Database/notification/changelog.yaml"]:
        require((ROOT / rel).is_file(), f"Missing fulfillment database changelog: {rel}")

    mailpit = re.search(r"^  mailpit:\n(.*?)(?=^  [a-zA-Z0-9_-]+:|\Z)", compose, re.M | re.S)
    require(mailpit is not None and "/mailpit" in mailpit.group(1) and "readyz" in mailpit.group(1),
            "Mailpit healthcheck must explicitly use its readyz endpoint")
    tomcat = re.search(r"^  tomcat:\n(.*?)(?=^networks:|\Z)", compose, re.M | re.S)
    require(tomcat is not None and "mailpit:" in tomcat.group(1) and "service_healthy" in tomcat.group(1),
            "Tomcat must wait for healthy Mailpit")
    require("notification-service-v1.0.0/actuator/health/readiness" in tomcat.group(1)
            and "templator-service-v1.0.0/actuator/health/readiness" in tomcat.group(1),
            "Tomcat healthcheck must include both fulfillment WARs")


def main() -> int:
    checks = [
        ("Conductor dedicated-stream topology", lambda: validate_stream_topology()),
    ]
    try:
        shared_subjects = checks[0][1]()
        print("[OK] Conductor dedicated-stream topology")
        validate_workflow_commands(shared_subjects)
        print("[OK] Workflow command subjects and durable consumers")
        validate_fulfillment_publishers()
        print("[OK] Templator/Notification result publishers and handlers")
        validate_internal_document_api()
        print("[OK] Internal PDF API, secrets and healthchecks")
        print("All fulfillment infrastructure contracts are consistent.")
        return 0
    except AssertionError as exc:
        print(f"[FAILED] {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
