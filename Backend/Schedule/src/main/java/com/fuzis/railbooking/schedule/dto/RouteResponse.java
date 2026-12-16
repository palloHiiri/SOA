package com.fuzis.railbooking.schedule.dto;

import com.fuzis.railbooking.schedule.entity.Route;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
@Schema(description = "Маршрут")
public class RouteResponse {

  @Schema(description = "Идентификатор")
  private Long id;

  @Schema(description = "Название")
  private String name;

  @Schema(description = "Станция отправления")
  private Long originId;

  @Schema(description = "Станция прибытия")
  private Long destinationId;

  public static RouteResponse from(Route value) {
    return new RouteResponse(
      value.getId(),
      value.getName(),
      value.getOriginId(),
      value.getDestinationId()
    );
  }
}
