import json
import re
import xml.etree.ElementTree as ET
from pathlib import Path
import yaml

ROOT = Path(__file__).resolve().parents[1]
MODULES = {
    "Clients": "client-service", "Tickets": "tickets-service", "Fleet": "fleet-service",
    "Schedule": "schedule-service", "Rating": "rating-service", "Booking": "booking-service",
    "Payments": "payments-service", "Orders": "orders-service", "Templator": "templator-service",
    "Notification": "notification-service",
}
compose = yaml.safe_load((ROOT / "docker-compose.standalone.yml").read_text())
services = compose["services"]
assert "tomcat" not in services
assert len(MODULES) == 10
for module, service in MODULES.items():
    config = services[service]
    assert config["environment"]["SPRING_PROFILES_ACTIVE"] == "docker"
    assert config["environment"]["CONSUL_DISCOVERY_HOSTNAME"] == service
    assert config["build"]["dockerfile"] == f"Backend/{module}/Dockerfile.jar"
    assert (ROOT / config["build"]["dockerfile"]).is_file()
    pom = ROOT / "Backend" / module / "pom-jar.xml"
    tree = ET.parse(pom)
    ns = {"m": "http://maven.apache.org/POM/4.0.0"}
    assert tree.findtext("m:packaging", namespaces=ns) == "jar"
    tomcat = [d for d in tree.findall(".//m:dependency", ns) if d.findtext("m:artifactId", namespaces=ns) == "spring-boot-starter-tomcat"]
    assert len(tomcat) == 1 and tomcat[0].find("m:scope", ns) is None
    app_main = yaml.safe_load((ROOT / "Backend" / module / "src/main/resources/application.yml").read_text())
    assert app_main["spring"]["application"]["name"] == service
    app_docker = ROOT / "Backend" / module / "src/main/resources/application-docker.yml"
    app = yaml.safe_load(app_docker.read_text())
    assert app["spring"]["cloud"]["consul"]["discovery"]["port"] == 8080
    assert "contextPath" not in app_docker.read_text()
    app_tomcat = yaml.safe_load((ROOT / "Backend" / module / "src/main/resources/application-tomcat.yml").read_text())
    discovery = app_tomcat["spring"]["cloud"]["consul"]["discovery"]
    assert discovery["hostname"] == "tomcat" and discovery["port"] == 8080
    assert "contextPath" in discovery["metadata"]
urls = json.loads(services["swagger-ui"]["environment"]["URLS"])
assert len(urls) == 10
assert {item["name"] for item in urls} == set(MODULES.values())
assert all(item["url"].endswith("/v3/api-docs") for item in urls)
print("Standalone topology, JAR POMs, Dockerfiles and Swagger URLS: OK")
