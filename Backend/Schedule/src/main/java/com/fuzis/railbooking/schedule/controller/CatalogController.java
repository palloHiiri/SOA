package com.fuzis.railbooking.schedule.controller;

import com.fuzis.railbooking.schedule.dto.*;
import com.fuzis.railbooking.schedule.entity.*;
import com.fuzis.railbooking.schedule.service.CatalogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/api/v1/schedule")
@Tag(name = "Schedule", description = "Управление железнодорожным каталогом")
public class CatalogController {

  private final CatalogService service;

  @GetMapping("/stations")
  @Operation(summary = "Список: Станция")
  public List<StationResponse> stations() {
    return service.stations().stream().map(StationResponse::from).toList();
  }

  @GetMapping("/stations/{id}")
  @Operation(summary = "Получить: Станция")
  public StationResponse station(@PathVariable @Positive Long id) {
    return StationResponse.from(service.station(id));
  }

  @PostMapping("/stations")
  @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
  @Operation(summary = "Создать: Станция")
  public StationResponse createStation(
    @Valid @RequestBody StationRequest request
  ) {
    return StationResponse.from(service.createStation(request));
  }

  @GetMapping("/routes")
  @Operation(summary = "Список: Маршрут")
  public List<RouteResponse> routes() {
    return service.routes().stream().map(RouteResponse::from).toList();
  }

  @GetMapping("/routes/{id}")
  @Operation(summary = "Получить: Маршрут")
  public RouteResponse route(@PathVariable @Positive Long id) {
    return RouteResponse.from(service.route(id));
  }

  @PostMapping("/routes")
  @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
  @Operation(summary = "Создать: Маршрут")
  public RouteResponse createRoute(@Valid @RequestBody RouteRequest request) {
    return RouteResponse.from(service.createRoute(request));
  }

  @GetMapping("/trips")
  @Operation(summary = "Список: Рейс")
  public List<TripResponse> trips() {
    return service.trips().stream().map(TripResponse::from).toList();
  }

  @GetMapping("/trips/{id}")
  @Operation(summary = "Получить: Рейс")
  public TripResponse trip(@PathVariable @Positive Long id) {
    return TripResponse.from(service.trip(id));
  }

  @PostMapping("/trips")
  @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
  @Operation(summary = "Создать: Рейс")
  public TripResponse createTrip(@Valid @RequestBody TripRequest request) {
    return TripResponse.from(service.createTrip(request));
  }

  @GetMapping("/trips/search")
  @Operation(summary = "Прямые рейсы по станциям и дате отправления (Москва)")
  public List<TripResponse> search(
    @RequestParam @Positive Long originId,
    @RequestParam @Positive Long destinationId,
    @RequestParam java.time.LocalDate date
  ) {
    return service
      .search(originId, destinationId, date)
      .stream()
      .map(TripResponse::from)
      .toList();
  }

  @PutMapping("/stations/{id}")
  @Operation(summary = "Изменить: Станция")
  public StationResponse updateStation(
    @PathVariable @Positive Long id,
    @Valid @RequestBody StationRequest request
  ) {
    return StationResponse.from(service.updateStation(id, request));
  }

  @DeleteMapping("/stations/{id}")
  @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
  @Operation(summary = "Удалить: Станция")
  public void deleteStation(@PathVariable @Positive Long id) {
    service.deleteStation(id);
  }

  @PutMapping("/routes/{id}")
  @Operation(summary = "Изменить: Маршрут")
  public RouteResponse updateRoute(
    @PathVariable @Positive Long id,
    @Valid @RequestBody RouteRequest request
  ) {
    return RouteResponse.from(service.updateRoute(id, request));
  }

  @DeleteMapping("/routes/{id}")
  @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
  @Operation(summary = "Удалить: Маршрут")
  public void deleteRoute(@PathVariable @Positive Long id) {
    service.deleteRoute(id);
  }

  @PutMapping("/trips/{id}")
  @Operation(summary = "Изменить черновик рейса")
  public TripResponse updateTrip(
    @PathVariable @Positive Long id,
    @Valid @RequestBody TripRequest request
  ) {
    return TripResponse.from(service.updateTrip(id, request));
  }

  @PostMapping("/trips/{id}/publish")
  @Operation(summary = "Зафиксировать расписание перед выпуском билетов")
  public TripResponse publishTrip(@PathVariable @Positive Long id) {
    return TripResponse.from(service.publishTrip(id));
  }

  @DeleteMapping("/trips/{id}")
  @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
  @Operation(summary = "Удалить черновик рейса")
  public void deleteTrip(@PathVariable @Positive Long id) {
    service.deleteTrip(id);
  }
}
