package com.fuzis.railbooking.schedule.service;

import com.fuzis.railbooking.common.utils.SerializableTransactionExecutor;
import com.fuzis.railbooking.schedule.dto.*;
import com.fuzis.railbooking.schedule.entity.*;
import com.fuzis.railbooking.schedule.repository.*;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class CatalogService {

  private final SerializableTransactionExecutor transactions;
  private final StationRepository stationRepository;
  private final RouteRepository routeRepository;
  private final TripRepository tripRepository;

  public List<Station> stations() {
    return transactions.execute(() ->
      stationRepository.findAll(org.springframework.data.domain.Sort.by("id"))
    );
  }

  public Station station(Long id) {
    return transactions.execute(() ->
      stationRepository
        .findById(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND))
    );
  }

  public Station createStation(StationRequest request) {
    return transactions.execute(() -> {
      Station result = new Station();
      result.setName(request.getName());
      result.setCity(request.getCity());
      return stationRepository.saveAndFlush(result);
    });
  }

  public List<Route> routes() {
    return transactions.execute(() ->
      routeRepository.findAll(org.springframework.data.domain.Sort.by("id"))
    );
  }

  public Route route(Long id) {
    return transactions.execute(() ->
      routeRepository
        .findById(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND))
    );
  }

  public Route createRoute(RouteRequest request) {
    return transactions.execute(() -> {
      if (
        request.getOriginId().equals(request.getDestinationId())
      ) throw new ResponseStatusException(
        HttpStatus.BAD_REQUEST,
        "Станции должны различаться"
      );
      for (Long id : List.of(request.getOriginId(), request.getDestinationId()))
        stationRepository
          .findById(id)
          .orElseThrow(() ->
            new ResponseStatusException(
              HttpStatus.NOT_FOUND,
              "Станция не найдена"
            )
          );
      Route result = new Route();
      result.setName(request.getName());
      result.setOriginId(request.getOriginId());
      result.setDestinationId(request.getDestinationId());
      return routeRepository.saveAndFlush(result);
    });
  }

  public List<Trip> trips() {
    return transactions.execute(() ->
      tripRepository.findAll(org.springframework.data.domain.Sort.by("id"))
    );
  }

  public Trip trip(Long id) {
    return transactions.execute(() ->
      tripRepository
        .findById(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND))
    );
  }

  public Trip createTrip(TripRequest request) {
    return transactions.execute(() -> {
      routeRepository
        .findById(request.getRouteId())
        .orElseThrow(() ->
          new ResponseStatusException(HttpStatus.NOT_FOUND, "Маршрут не найден")
        );
      if (
        !request.getArrival().isAfter(request.getDeparture())
      ) throw new ResponseStatusException(
        HttpStatus.BAD_REQUEST,
        "Прибытие должно быть после отправления"
      );
      if (
        tripRepository.existsByTrainIdAndDepartureLessThanAndArrivalGreaterThan(
          request.getTrainId(),
          request.getArrival(),
          request.getDeparture()
        )
      ) throw new ResponseStatusException(
        HttpStatus.CONFLICT,
        "Состав уже назначен на это время"
      );
      Trip result = new Trip();
      result.setRouteId(request.getRouteId());
      result.setTrainId(request.getTrainId());
      result.setDeparture(request.getDeparture());
      result.setArrival(request.getArrival());
      return tripRepository.saveAndFlush(result);
    });
  }

  public List<Trip> search(
    Long originId,
    Long destinationId,
    java.time.LocalDate date
  ) {
    var start = date
      .atStartOfDay(java.time.ZoneId.of("Europe/Moscow"))
      .toOffsetDateTime();
    return transactions.execute(() ->
      tripRepository.search(originId, destinationId, start, start.plusDays(1))
    );
  }

  public Station updateStation(Long id, StationRequest request) {
    return transactions.execute(() -> {
      var result = stationRepository
        .findById(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
      result.setName(request.getName());
      result.setCity(request.getCity());
      return stationRepository.saveAndFlush(result);
    });
  }

  public void deleteStation(Long id) {
    transactions.execute(() -> {
      var result = stationRepository
        .findById(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
      stationRepository.delete(result);
      stationRepository.flush();
      return null;
    });
  }

  public Route updateRoute(Long id, RouteRequest request) {
    return transactions.execute(() -> {
      var result = routeRepository
        .findById(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
      if (
        !result.getOriginId().equals(request.getOriginId()) ||
        !result.getDestinationId().equals(request.getDestinationId())
      ) throw new ResponseStatusException(
        HttpStatus.CONFLICT,
        "Для изменения станций создайте новый маршрут"
      );
      result.setName(request.getName());
      result.setOriginId(request.getOriginId());
      result.setDestinationId(request.getDestinationId());
      return routeRepository.saveAndFlush(result);
    });
  }

  public void deleteRoute(Long id) {
    transactions.execute(() -> {
      var result = routeRepository
        .findById(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
      routeRepository.delete(result);
      routeRepository.flush();
      return null;
    });
  }

  public Trip updateTrip(Long id, TripRequest request) {
    return transactions.execute(() -> {
      Trip result = tripRepository
        .findById(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
      requireDraft(result);
      routeRepository
        .findById(request.getRouteId())
        .orElseThrow(() ->
          new ResponseStatusException(HttpStatus.NOT_FOUND, "Маршрут не найден")
        );
      if (
        !request.getArrival().isAfter(request.getDeparture())
      ) throw new ResponseStatusException(
        HttpStatus.BAD_REQUEST,
        "Прибытие должно быть после отправления"
      );
      if (
        tripRepository.existsByTrainIdAndIdNotAndDepartureLessThanAndArrivalGreaterThan(
          request.getTrainId(),
          id,
          request.getArrival(),
          request.getDeparture()
        )
      ) throw new ResponseStatusException(
        HttpStatus.CONFLICT,
        "Состав уже назначен на это время"
      );
      result.setRouteId(request.getRouteId());
      result.setTrainId(request.getTrainId());
      result.setDeparture(request.getDeparture());
      result.setArrival(request.getArrival());
      return tripRepository.saveAndFlush(result);
    });
  }

  public Trip publishTrip(Long id) {
    return transactions.execute(() -> {
      Trip result = tripRepository
        .findById(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
      if ("PUBLISHED".equals(result.getStatus())) return result;
      if (
        !result.getDeparture().isAfter(java.time.OffsetDateTime.now())
      ) throw new ResponseStatusException(
        HttpStatus.CONFLICT,
        "Рейс уже отправился"
      );
      result.setStatus("PUBLISHED");
      return tripRepository.saveAndFlush(result);
    });
  }

  public void deleteTrip(Long id) {
    transactions.execute(() -> {
      Trip result = tripRepository
        .findById(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
      requireDraft(result);
      tripRepository.delete(result);
      tripRepository.flush();
      return null;
    });
  }

  private void requireDraft(Trip trip) {
    if (!"DRAFT".equals(trip.getStatus())) throw new ResponseStatusException(
      HttpStatus.CONFLICT,
      "Опубликованное расписание неизменно: создайте новый рейс"
    );
  }
}
