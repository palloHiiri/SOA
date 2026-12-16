package com.fuzis.railbooking.fleet.controller;

import com.fuzis.railbooking.fleet.dto.*;
import com.fuzis.railbooking.fleet.entity.*;
import com.fuzis.railbooking.fleet.service.CatalogService;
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
@RequestMapping("/api/v1/fleet")
@Tag(name = "Fleet", description = "Управление железнодорожным каталогом")
public class CatalogController {

  private final CatalogService service;

  @GetMapping("/depots")
  @Operation(summary = "Список: Депо")
  public List<DepotResponse> depots() {
    return service.depots().stream().map(DepotResponse::from).toList();
  }

  @GetMapping("/depots/{id}")
  @Operation(summary = "Получить: Депо")
  public DepotResponse depot(@PathVariable @Positive Long id) {
    return DepotResponse.from(service.depot(id));
  }

  @PostMapping("/depots")
  @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
  @Operation(summary = "Создать: Депо")
  public DepotResponse createDepot(@Valid @RequestBody DepotRequest request) {
    return DepotResponse.from(service.createDepot(request));
  }

  @GetMapping("/trains")
  @Operation(summary = "Список: Состав")
  public List<TrainResponse> trains() {
    return service.trains().stream().map(TrainResponse::from).toList();
  }

  @GetMapping("/trains/{id}")
  @Operation(summary = "Получить: Состав")
  public TrainResponse train(@PathVariable @Positive Long id) {
    return TrainResponse.from(service.train(id));
  }

  @PostMapping("/trains")
  @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
  @Operation(summary = "Создать: Состав")
  public TrainResponse createTrain(@Valid @RequestBody TrainRequest request) {
    return TrainResponse.from(service.createTrain(request));
  }

  @GetMapping("/carriages")
  @Operation(summary = "Список: Вагон")
  public List<CarriageResponse> carriages() {
    return service.carriages().stream().map(CarriageResponse::from).toList();
  }

  @GetMapping("/carriages/{id}")
  @Operation(summary = "Получить: Вагон")
  public CarriageResponse carriage(@PathVariable @Positive Long id) {
    return CarriageResponse.from(service.carriage(id));
  }

  @PostMapping("/carriages")
  @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
  @Operation(summary = "Создать: Вагон")
  public CarriageResponse createCarriage(
    @Valid @RequestBody CarriageRequest request
  ) {
    return CarriageResponse.from(service.createCarriage(request));
  }

  @GetMapping("/trains/{id}/carriages")
  @Operation(summary = "Вагоны состава")
  public List<CarriageResponse> carriagesByTrain(
    @PathVariable @Positive Long id
  ) {
    return service
      .carriagesByTrain(id)
      .stream()
      .map(CarriageResponse::from)
      .toList();
  }

  @PutMapping("/depots/{id}")
  @Operation(summary = "Изменить: Депо")
  public DepotResponse updateDepot(
    @PathVariable @Positive Long id,
    @Valid @RequestBody DepotRequest request
  ) {
    return DepotResponse.from(service.updateDepot(id, request));
  }

  @DeleteMapping("/depots/{id}")
  @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
  @Operation(summary = "Удалить: Депо")
  public void deleteDepot(@PathVariable @Positive Long id) {
    service.deleteDepot(id);
  }

  @PutMapping("/trains/{id}")
  @Operation(summary = "Изменить: Состав")
  public TrainResponse updateTrain(
    @PathVariable @Positive Long id,
    @Valid @RequestBody TrainRequest request
  ) {
    return TrainResponse.from(service.updateTrain(id, request));
  }

  @DeleteMapping("/trains/{id}")
  @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
  @Operation(summary = "Удалить: Состав")
  public void deleteTrain(@PathVariable @Positive Long id) {
    service.deleteTrain(id);
  }

  @PutMapping("/carriages/{id}")
  @Operation(summary = "Изменить: Вагон")
  public CarriageResponse updateCarriage(
    @PathVariable @Positive Long id,
    @Valid @RequestBody CarriageRequest request
  ) {
    return CarriageResponse.from(service.updateCarriage(id, request));
  }

  @DeleteMapping("/carriages/{id}")
  @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
  @Operation(summary = "Удалить: Вагон")
  public void deleteCarriage(@PathVariable @Positive Long id) {
    service.deleteCarriage(id);
  }
}
