package com.fuzis.railbooking.clients.client;

import com.fuzis.railbooking.clients.dto.AvailabilityRequest;
import com.fuzis.railbooking.clients.dto.AvailabilityResponse;
import com.fuzis.railbooking.common.utils.ServiceUrlResolver;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class BookingAvailabilityClient {
    private final RestClient restClient;
    private final ServiceUrlResolver serviceUrlResolver;

    public BookingAvailabilityClient(RestClient.Builder builder, ServiceUrlResolver serviceUrlResolver) {
        this.restClient = builder.build();
        this.serviceUrlResolver = serviceUrlResolver;
    }

    public boolean isAvailable(UUID ticketId) {
        try {
            AvailabilityResponse response = restClient.post()
                .uri(serviceUrlResolver.resolve("booking-service", "/api/v1/bookings/availability-checks"))
                .headers(headers -> {
                    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
                    if (authentication instanceof JwtAuthenticationToken jwt) {
                        headers.setBearerAuth(jwt.getToken().getTokenValue());
                    }
                })
                .body(new AvailabilityRequest(ticketId))
                .retrieve().body(AvailabilityResponse.class);
            return response != null && response.isAvailable();
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (RestClientException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Booking Service availability check failed", exception);
        }
    }

}
