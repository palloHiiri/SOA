package com.fuzis.railbooking.tickets.client;

import com.fuzis.railbooking.tickets.dto.CatalogData;
import java.time.LocalDate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

@Component
public class CatalogClient {

  private final RestClient schedule;
  private final RestClient fleet;

  public CatalogClient(
    @Value(
      "${SCHEDULE_SERVICE_URL:http://localhost:8082/schedule-service-v1.0.0}"
    ) String scheduleUrl,
    @Value(
      "${FLEET_SERVICE_URL:http://localhost:8082/fleet-service-v1.0.0}"
    ) String fleetUrl
  ) {
    var factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(3000);
    factory.setReadTimeout(5000);
    schedule = RestClient.builder()
      .requestFactory(factory)
      .baseUrl(scheduleUrl)
      .build();
    fleet = RestClient.builder()
      .requestFactory(factory)
      .baseUrl(fleetUrl)
      .build();
  }

  public CatalogData.Trip[] search(
    Long originId,
    Long destinationId,
    LocalDate date,
    String token
  ) {
    return call(() ->
      schedule
        .get()
        .uri(
          "/api/v1/schedule/trips/search?originId={o}&destinationId={d}&date={date}",
          originId,
          destinationId,
          date
        )
        .headers(h -> h.setBearerAuth(token))
        .retrieve()
        .body(CatalogData.Trip[].class)
    );
  }

  public CatalogData.Trip trip(Long id, String token) {
    return call(() ->
      schedule
        .get()
        .uri("/api/v1/schedule/trips/{id}", id)
        .headers(h -> h.setBearerAuth(token))
        .retrieve()
        .body(CatalogData.Trip.class)
    );
  }

  public CatalogData.Carriage[] carriages(Long id, String token) {
    return call(() ->
      fleet
        .get()
        .uri("/api/v1/fleet/trains/{id}/carriages", id)
        .headers(h -> h.setBearerAuth(token))
        .retrieve()
        .body(CatalogData.Carriage[].class)
    );
  }

  private <T> T call(java.util.function.Supplier<T> action) {
    try {
      T result = action.get();
      if (result == null) throw new ResponseStatusException(
        HttpStatus.BAD_GATEWAY,
        "Пустой ответ каталога"
      );
      return result;
    } catch (org.springframework.web.client.RestClientResponseException e) {
      if (e.getStatusCode().value() == 404) throw new ResponseStatusException(
        HttpStatus.NOT_FOUND,
        "Запись каталога не найдена"
      );
      throw new ResponseStatusException(
        HttpStatus.BAD_GATEWAY,
        "Каталог недоступен"
      );
    } catch (org.springframework.web.client.RestClientException e) {
      throw new ResponseStatusException(
        HttpStatus.SERVICE_UNAVAILABLE,
        "Каталог недоступен"
      );
    }
  }
}
