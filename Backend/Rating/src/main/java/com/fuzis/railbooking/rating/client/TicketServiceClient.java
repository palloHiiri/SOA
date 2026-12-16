package com.fuzis.railbooking.rating.client;

import com.fuzis.railbooking.common.utils.ServiceUrlResolver;
import com.fuzis.railbooking.rating.dto.TicketData;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class TicketServiceClient {
    private final ServiceUrlResolver urls;
    private final RestClient restClient;
    private final String tokenUrl;
    private final String clientId;
    private final String clientSecret;
    private volatile String accessToken;
    private volatile long tokenExpiresAt;

    public TicketServiceClient(ServiceUrlResolver urls, RestClient.Builder builder,
            @Value("${rating.tickets.token-url}") String tokenUrl,
            @Value("${rating.tickets.client-id}") String clientId,
            @Value("${rating.tickets.client-secret}") String clientSecret) {
        this.urls = urls;
        this.restClient = builder.build();
        this.tokenUrl = tokenUrl;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    public List<TicketData> getTickets(List<UUID> ticketIds) {
        try {
            JsonNode response = restClient.post()
                .uri(urls.resolve("tickets-service", "/api/v1/tickets/bulk"))
                .headers(headers -> headers.setBearerAuth(accessToken()))
                .body(Map.of("ticketIds", ticketIds))
                .retrieve()
                .body(JsonNode.class);

            if (response == null || !response.path("tickets").isArray()) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Invalid response from Tickets Service");
            }

            return java.util.stream.StreamSupport.stream(response.path("tickets").spliterator(), false)
                .map(item -> {
                    if (!item.hasNonNull("ticketId") || !item.hasNonNull("carriageId")
                            || !item.hasNonNull("ticketTypeCode") || !item.get("carriageId").canConvertToLong()
                            || item.path("carriageId").asLong() <= 0 || item.path("ticketTypeCode").asText().isBlank()) {
                        throw new IllegalArgumentException("Invalid ticket data");
                    }
                    return new TicketData(UUID.fromString(item.get("ticketId").asText()),
                        item.get("carriageId").asLong(), item.get("ticketTypeCode").asText());
                })
                .toList();
        } catch (RestClientException | IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Tickets Service is unavailable", exception);
        }
    }

    private String accessToken() {
        if (accessToken != null && System.currentTimeMillis() < tokenExpiresAt - 30_000) {
            return accessToken;
        }
        synchronized (this) {
            if (accessToken != null && System.currentTimeMillis() < tokenExpiresAt - 30_000) {
                return accessToken;
            }
            try {
                LinkedMultiValueMap<String, String> form = new LinkedMultiValueMap<>();
                form.add("grant_type", "client_credentials");
                form.add("client_id", clientId);
                form.add("client_secret", clientSecret);
                JsonNode response = restClient.post()
                    .uri(tokenUrl)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(JsonNode.class);
                if (response == null || !response.hasNonNull("access_token")) {
                    throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Invalid token response from Keycloak");
                }
                accessToken = response.get("access_token").asText();
                tokenExpiresAt = System.currentTimeMillis()
                    + response.path("expires_in").asLong(60) * 1000;
                return accessToken;
            } catch (RestClientException exception) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Could not authenticate Rating Service", exception);
            }
        }
    }

}
