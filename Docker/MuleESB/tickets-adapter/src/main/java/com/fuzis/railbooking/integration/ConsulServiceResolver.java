package com.fuzis.railbooking.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

public final class ConsulServiceResolver {
    private static final String SERVICE_NAME = "tickets-soap-service";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(3))
        .build();
    private static final AtomicInteger INSTANCE_INDEX = new AtomicInteger();

    private ConsulServiceResolver() {
    }

    public static String resolveEndpoint() throws Exception {
        String consulUrl = System.getenv().getOrDefault("CONSUL_URL", "http://consul:8500");
        URI uri = URI.create(consulUrl + "/v1/health/service/" + SERVICE_NAME + "?passing=true");
        HttpRequest request = HttpRequest.newBuilder(uri)
            .timeout(Duration.ofSeconds(3))
            .GET()
            .build();

        HttpResponse<String> response = HTTP.send(request,
            HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        if (response.statusCode() != 200) {
            throw new IllegalStateException("Could not discover Tickets SOAP service");
        }

        JsonNode instances = JSON.readTree(response.body());
        if (!instances.isArray() || instances.isEmpty()) {
            throw new IllegalStateException("No healthy Tickets SOAP instances found");
        }

        JsonNode instance = instances.get(Math.floorMod(INSTANCE_INDEX.getAndIncrement(), instances.size()));
        JsonNode service = instance.path("Service");
        String address = service.path("Address").asText();

        if (address.isBlank()) {
            address = instance.path("Node").path("Address").asText();
        }

        int port = service.path("Port").asInt();
        String contextPath = service.path("Meta").path("contextPath").asText("");

        if (address.isBlank() || port <= 0) {
            throw new IllegalStateException("Invalid Tickets SOAP instance in Consul");
        }

        if (contextPath.endsWith("/")) {
            contextPath = contextPath.substring(0, contextPath.length() - 1);
        }

        return "http://" + address + ":" + port + contextPath + "/ws/tickets";
    }
}
