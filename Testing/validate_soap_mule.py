#!/usr/bin/env python3
"""Static checks for the Tickets SOAP and Mule REST adapter integration."""

from __future__ import annotations

import json
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def require(condition: bool, message: str) -> None:
    if not condition:
        raise AssertionError(message)


def read(path: str) -> str:
    return (ROOT / path).read_text(encoding="utf-8")


def main() -> int:
    ticket_java = ROOT / "Backend/Tickets/src/main/java"
    controllers = list(ticket_java.rglob("*Controller.java"))
    require(not controllers, "Tickets must not expose REST controllers")

    endpoint = read("Backend/Tickets/src/main/java/com/fuzis/railbooking/tickets/soap/TicketsSoapEndpoint.java")
    operations = [
        "getTicketTypes", "getTicketById", "getTicketsByTripAndCarriage", "getTicketsBulk",
        "batchCheckTickets", "searchTrips", "publishTripTickets",
    ]
    for operation in operations:
        require(f'localPart = "{operation}Request"' in endpoint,
                f"Tickets SOAP endpoint is missing {operation}")

    wsdl = ET.parse(ROOT / "Backend/Tickets/src/main/resources/wsdl/tickets.wsdl").getroot()
    namespaces = {"wsdl": "http://schemas.xmlsoap.org/wsdl/", "soap": "http://schemas.xmlsoap.org/wsdl/soap/"}
    binding = wsdl.find("wsdl:binding", namespaces)
    require(binding is not None, "Tickets WSDL has no binding")
    soap_binding = binding.find("soap:binding", namespaces)
    require(soap_binding is not None and soap_binding.attrib.get("style") == "document",
            "Tickets WSDL must use document style")
    require(soap_binding.attrib.get("transport") == "http://schemas.xmlsoap.org/soap/http",
            "Tickets WSDL must use SOAP over HTTP")
    require(len(binding.findall("wsdl:operation", namespaces)) == len(operations),
            "Tickets WSDL operations differ from the SOAP endpoint")

    mule_xml = read("Docker/MuleESB/tickets-adapter/src/main/mule/tickets-adapter.xml")
    require("java:invoke-static" in mule_xml and "mule-java.xsd" in mule_xml,
            "Mule adapter must use the Java module only for Consul service discovery")
    require("ee:transform" not in mule_xml and "mule/ee/core" not in mule_xml,
            "Mule Kernel Community adapter must not depend on EE Transform")
    require("fun asArray(value)" in mule_xml,
            "SOAP XML singleton/repeated elements must be normalized before collection mapping")
    require("if (payload is Object) payload" in mule_xml,
            "Mule must keep JSON request bodies already deserialized by the HTTP listener")
    require("payload is String or payload is Binary" in mule_xml and "read(payload, 'application/json')" in mule_xml,
            "Mule may parse raw JSON text/binary, but must not pass a DataWeave Object to read()")
    require("read(payload, 'application/json') else {}" not in mule_xml,
            "Mule requestBody must not unconditionally call read() on an already parsed payload")
    for collection in [
        "operationResponse.tns#ticketTypes.tns#ticketType",
        "operationResponse.tns#tickets.tns#ticket",
        "operationResponse.tns#existingTicketIds.tns#ticketId",
        "operationResponse.tns#trips.tns#tripResult",
        "item.tns#tickets.tns#ticket",
    ]:
        require(f"asArray({collection})" in mule_xml,
                f"SOAP collection {collection} must support singleton and repeated XML elements")
    require("write({message:" in mule_xml,
            "Mule error payloads must be serialized as JSON text, not Java Map objects")
    resolver_path = ROOT / "Docker/MuleESB/tickets-adapter/src/main/java/com/fuzis/railbooking/integration/ConsulServiceResolver.java"
    require(resolver_path.exists(), "Mule must include the Consul endpoint resolver")
    resolver = resolver_path.read_text(encoding="utf-8")
    require('SERVICE_NAME = "tickets-soap-service"' in resolver,
            "Mule must discover the SOAP service through Consul")
    bridge_path = ROOT / "Docker/MuleESB/tickets-adapter/src/main/java/com/fuzis/railbooking/integration/TicketsSoapBridge.java"
    require(not bridge_path.exists(), "REST/SOAP mapping must remain declarative in Mule XML/DataWeave")

    for path in [
        "/api/v1/tickets", "/api/v1/tickets/{ticketId}", "/api/v1/tickets/bulk",
        "/api/v1/tickets/batch-check", "/api/v1/tickets/ticket-types",
        "/api/v1/tickets/search", "/api/v1/tickets/trips/{tripId}/publish",
    ]:
        require(f'path="{path}"' in mule_xml, f"Mule flow is missing REST route {path}")

    artifact = json.loads(read("Docker/MuleESB/tickets-adapter/mule-artifact.json"))
    require(artifact.get("minMuleVersion") == "4.9.0",
            "Mule artifact descriptor must match the pinned Community runtime 4.9.0")
    require(artifact.get("requiredProduct") == "MULE",
            "Mule application must explicitly target Community Edition")
    pom_text = read("Docker/MuleESB/tickets-adapter/pom.xml")
    require("<app.runtime>4.9.0</app.runtime>" in pom_text,
            "Mule Maven build must target the pinned runtime 4.9.0")
    require("<mule.maven.plugin.version>4.10.4</mule.maven.plugin.version>" in pom_text,
            "Mule Maven Plugin must use version 4.10.4")
    require("<mule.java.module.version>1.2.13</mule.java.module.version>" in pom_text,
            "Mule Java Module must use the pinned Community-compatible 1.2.13 release")
    require("<mule.http.connector.version>1.11.3</mule.http.connector.version>" in pom_text,
            "Mule HTTP Connector must use the pinned 1.11.3 release")
    require(not (ROOT / "Docker/MuleESB/tickets-adapter/src/main/resources/mule-artifact.json").exists(),
            "Mule artifact descriptor must be at the application project root, not resources")

    pom = ET.parse(ROOT / "Docker/MuleESB/tickets-adapter/pom.xml").getroot()
    deps = {item.findtext("{*}artifactId") for item in pom.findall(".//{*}dependency")}
    require("mule-java-module" in deps and "mule-http-connector" in deps,
            "Mule application must package the Java and HTTP modules")
    dockerfile = read("Docker/MuleESB/Dockerfile")
    require("# syntax=docker/dockerfile:1.7" in dockerfile and "--mount=type=cache,target=/root/.m2" in dockerfile,
            "Mule Docker build must use BuildKit Maven dependency caching")
    require("ARG MULE_VERSION=4.9.0" in dockerfile,
            "Mule Docker runtime must match the application's tested 4.9.0 baseline")
    require("mvn -B -DskipTests package" in dockerfile and "mvn -U" not in dockerfile,
            "Mule Docker build must keep cached Maven dependency resolution")

    compose = read("docker-compose.yml")
    mule_service = compose.split("\n  mule-esb:", 1)[1].split("\n  swagger-ui:", 1)[0]
    require("service_healthy" in mule_service and "tomcat:" in mule_service,
            "Mule must wait for healthy Tomcat")
    require("mule-esb:" in compose.split("\n  apisix-bootstrap:", 1)[1].split("\n  tomcat:", 1)[0],
            "APISIX bootstrap must wait for healthy Mule")
    require("haproxy" not in compose.lower(), "Tomcat Compose must not use HAProxy")

    for filename in ["tickets-service-v1.json.template", "tickets-reference-data.json", "openapi-tickets-service.json"]:
        route = json.loads(read(f"Docker/apisix/routes/{filename}"))
        require(route["upstream"].get("service_name") == "tickets-service",
                f"{filename} must route to the Mule REST adapter service")
        require("consul-context-path" not in route.get("plugins", {}),
                f"{filename} must not apply a Tomcat context path to Mule")

    for service in ["Booking", "Rating", "Orders"]:
        sources = list((ROOT / "Backend" / service / "src/main/java").rglob("*.java"))
        callers = [path for path in sources if "tickets-service" in path.read_text(encoding="utf-8")]
        require(bool(callers), f"{service} must continue to use the unchanged tickets-service REST contract")

    print("Tickets SOAP contract, declarative Mule/DataWeave adapter, Consul routing and REST consumers: OK")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
