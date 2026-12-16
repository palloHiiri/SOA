package com.fuzis.railbooking.schedule.dto;

import com.fuzis.railbooking.schedule.entity.Trip;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
@Schema(description = "Рейс")
public class TripResponse {

  @Schema(description = "Состояние: DRAFT или PUBLISHED")
  private String status;

  @Schema(description = "Идентификатор")
  private Long id;

  @Schema(description = "Идентификатор маршрута")
  private Long routeId;

  @Schema(description = "Идентификатор состава")
  private Long trainId;

  @Schema(description = "Дата и время отправления с часовым поясом")
  private OffsetDateTime departure;

  @Schema(description = "Дата и время прибытия с часовым поясом")
  private OffsetDateTime arrival;

  public static TripResponse from(Trip value) {
    return new TripResponse(
      value.getStatus(),
      value.getId(),
      value.getRouteId(),
      value.getTrainId(),
      value.getDeparture(),
      value.getArrival()
    );
  }
}
