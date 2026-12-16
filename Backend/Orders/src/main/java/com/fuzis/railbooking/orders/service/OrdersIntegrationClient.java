package com.fuzis.railbooking.orders.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fuzis.railbooking.common.utils.ServiceUrlResolver;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

@Component
public class OrdersIntegrationClient {
    private static final Logger log = LoggerFactory.getLogger(OrdersIntegrationClient.class);
    private final RestClient http;
    private final ServiceUrlResolver urls;
    private final ObjectMapper mapper;
    private final String tokenUri;
    private final String clientId;
    private final String clientSecret;

    public OrdersIntegrationClient(ServiceUrlResolver urls, ObjectMapper mapper,
            @Value("${orders.oauth.token-uri}") String tokenUri,
            @Value("${orders.oauth.client-id}") String clientId,
            @Value("${orders.oauth.client-secret}") String clientSecret,
            @Value("${orders.integration.connect-timeout:5s}") Duration connectTimeout,
            @Value("${orders.integration.read-timeout:20s}") Duration readTimeout) {
        this.urls = urls; this.mapper = mapper; this.tokenUri = tokenUri; this.clientId = clientId; this.clientSecret = clientSecret;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(connectTimeout);
        requestFactory.setReadTimeout(readTimeout);
        this.http = RestClient.builder().requestFactory(requestFactory).build();
    }

    public JsonNode checkoutContext(List<UUID> cartItemIds, String userToken) {
        URI uri = urls.resolve("client-service", "/internal/api/v1/clients/me/checkout-context?" +
            String.join("&", cartItemIds.stream().map(id -> "cartItemIds=" + id).toList()));
        return http.get().uri(uri).headers(h -> h.setBearerAuth(userToken)).retrieve().body(JsonNode.class);
    }

    public JsonNode ticketDetails(List<UUID> ticketIds) {
        ObjectNode body = mapper.createObjectNode(); ArrayNode ids = body.putArray("ticketIds"); ticketIds.forEach(id -> ids.add(id.toString()));
        return post("tickets-service", "/api/v1/tickets/bulk", body);
    }

    public JsonNode prices(JsonNode checkoutContext) {
        ObjectNode body = mapper.createObjectNode(); ArrayNode items = body.putArray("items");
        for (JsonNode cartItem : checkoutContext.path("cartItems")) {
            String passengerId = cartItem.path("passengerId").asText();
            JsonNode passenger = checkoutContext.path("passengers").path(passengerId);
            ObjectNode item = items.addObject(); item.put("ticketId", cartItem.path("ticketId").asText());
            JsonNode benefit = passenger.path("benefitTypeCode");
            if (benefit.isTextual()) item.put("benefitType", benefit.asText());
        }
        return post("rating-service", "/api/v1/rating/calculate/bulk", body);
    }

    public JsonNode scheduleDetails(long tripId, String userToken) {
        JsonNode trip = get("/api/v1/schedule/trips/" + tripId, userToken);
        long routeId = trip.path("routeId").asLong(-1);
        if (routeId <= 0) throw new IllegalStateException("Schedule returned a trip without a route");
        JsonNode route = get("/api/v1/schedule/routes/" + routeId, userToken);
        long originId = route.path("originId").asLong(-1);
        long destinationId = route.path("destinationId").asLong(-1);
        if (originId <= 0 || destinationId <= 0) throw new IllegalStateException("Schedule returned an invalid route");

        ObjectNode result = mapper.createObjectNode();
        result.set("trip", trip);
        result.set("route", route);
        result.set("origin", get("/api/v1/schedule/stations/" + originId, userToken));
        result.set("destination", get("/api/v1/schedule/stations/" + destinationId, userToken));
        return result;
    }

    private JsonNode get(String path, String userToken) {
        URI uri = urls.resolve("schedule-service", path);
        JsonNode response = http.get().uri(uri).headers(h -> h.setBearerAuth(userToken)).retrieve().body(JsonNode.class);
        if (response == null || !response.isObject()) throw new IllegalStateException("Schedule returned an empty response");
        return response;
    }

    public JsonNode checkAvailability(List<UUID> ticketIds) {
        ObjectNode body = mapper.createObjectNode(); ArrayNode ids = body.putArray("ticketIds"); ticketIds.forEach(id -> ids.add(id.toString()));
        return post("booking-service", "/api/v1/bookings/availability-checks/batch", body);
    }

    public JsonNode clearCart(Long clientId, UUID orderId, List<UUID> cartItemIds) {
        ObjectNode body = mapper.createObjectNode(); body.put("orderId", orderId.toString());
        ArrayNode ids = body.putArray("cartItemIds"); cartItemIds.forEach(id -> ids.add(id.toString()));
        return post("client-service", "/internal/api/v1/clients/" + clientId + "/cart/clear-for-order", body);
    }

    public JsonNode restoreCart(Long clientId, UUID orderId, JsonNode cartItems) {
        ObjectNode body = mapper.createObjectNode(); body.put("orderId", orderId.toString()); body.set("cartItems", cartItems);
        return post("client-service", "/internal/api/v1/clients/" + clientId + "/cart/restore-for-order", body);
    }

    private JsonNode post(String service, String path, JsonNode body) {
        long started = System.nanoTime();
        try {
            String token = serviceToken();
            URI uri = urls.resolve(service, path);
            JsonNode response = http.post().uri(uri).contentType(MediaType.APPLICATION_JSON)
                .headers(h -> h.setBearerAuth(token)).body(body).retrieve().body(JsonNode.class);
            log.info("Orders integration call completed: service={}, path={}, elapsedMs={}",
                service, path, elapsedMillis(started));
            return response;
        } catch (RuntimeException exception) {
            log.error("Orders integration call failed: service={}, path={}, elapsedMs={}, cause={}",
                service, path, elapsedMillis(started), exception.getMessage(), exception);
            throw exception;
        }
    }

    private String serviceToken() {
        long started = System.nanoTime();
        try {
            LinkedMultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("grant_type", "client_credentials"); form.add("client_id", clientId); form.add("client_secret", clientSecret);
            JsonNode response = http.post().uri(tokenUri).contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form)
                .retrieve().body(JsonNode.class);
            if (response == null || !response.path("access_token").isTextual()) {
                throw new IllegalStateException("Could not obtain Orders service token");
            }
            log.debug("Orders service token acquired in {}ms", elapsedMillis(started));
            return response.path("access_token").asText();
        } catch (RuntimeException exception) {
            log.error("Could not obtain Orders service token from configured identity provider after {}ms: {}",
                elapsedMillis(started), exception.getMessage(), exception);
            throw exception;
        }
    }

    private long elapsedMillis(long started) {
        return Duration.ofNanos(System.nanoTime() - started).toMillis();
    }
}
