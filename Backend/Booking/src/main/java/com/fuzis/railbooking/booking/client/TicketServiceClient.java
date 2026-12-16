package com.fuzis.railbooking.booking.client;

import com.fuzis.railbooking.booking.dto.TicketBatchCheckRequest;
import com.fuzis.railbooking.booking.dto.TicketBatchCheckResponse;
import com.fuzis.railbooking.common.utils.ServiceUrlResolver;
import java.util.List;
import java.util.UUID;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class TicketServiceClient {
    private final ServiceUrlResolver urls;
    private final String tokenUrl;
    private final String clientId;
    private final String clientSecret;
    private volatile String accessToken;
    private volatile long tokenExpiresAt;

    public TicketServiceClient(ServiceUrlResolver urls,
            @org.springframework.beans.factory.annotation.Value("${booking.tickets.token-url}") String tokenUrl,
            @org.springframework.beans.factory.annotation.Value("${booking.tickets.client-id}") String clientId,
            @org.springframework.beans.factory.annotation.Value("${booking.tickets.client-secret}") String clientSecret) {
        this.urls = urls;
        this.tokenUrl = tokenUrl;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    public List<UUID> findByTripAndCarriage(Long tripId, Long carriageId) {
        try {
            JsonNode response = RestClient.create().get()
                .uri(urls.resolve("tickets-service", "/api/v1/tickets?tripId=" + tripId + "&carriageId=" + carriageId))
                .headers(headers -> headers.setBearerAuth(accessToken()))
                .retrieve().body(JsonNode.class);
            if (response == null || !response.isArray()) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Invalid response from Tickets Service");
            }
            List<UUID> ids = new java.util.ArrayList<>();
            response.forEach(item -> {
                if (item.hasNonNull("ticketId")) ids.add(UUID.fromString(item.get("ticketId").asText()));
            });
            return ids;
        } catch (RestClientException | IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Tickets Service is unavailable", exception);
        }
    }

    private String accessToken() {
        if (accessToken != null && System.currentTimeMillis() < tokenExpiresAt - 30_000) return accessToken;
        synchronized (this) {
            if (accessToken != null && System.currentTimeMillis() < tokenExpiresAt - 30_000) return accessToken;
            try {
                org.springframework.util.LinkedMultiValueMap<String, String> form = new org.springframework.util.LinkedMultiValueMap<>();
                form.add("grant_type", "client_credentials");
                form.add("client_id", clientId);
                form.add("client_secret", clientSecret);
                JsonNode response = RestClient.create().post().uri(tokenUrl)
                    .contentType(org.springframework.http.MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form).retrieve().body(JsonNode.class);
                if (response == null || !response.hasNonNull("access_token")) {
                    throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Invalid token response from Keycloak");
                }
                accessToken = response.get("access_token").asText();
                tokenExpiresAt = System.currentTimeMillis() + response.path("expires_in").asLong(60) * 1000;
                return accessToken;
            } catch (RestClientException exception) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Could not authenticate Booking Service", exception);
            }
        }
    }

    public List<UUID> findExisting(List<UUID> ticketIds) {
        try {
            TicketBatchCheckResponse response = RestClient.create()
                .post()
                .uri(urls.resolve("tickets-service", "/api/v1/tickets/batch-check"))
                .headers(headers -> headers.setBearerAuth(accessToken()))
                .body(new TicketBatchCheckRequest(ticketIds))
                .retrieve()
                .body(TicketBatchCheckResponse.class);
            if (response == null || response.getExistingTicketIds() == null) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Invalid response from Tickets Service");
            }
            return response.getExistingTicketIds();
        } catch (RestClientException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Tickets Service is unavailable", exception);
        }
    }
}
