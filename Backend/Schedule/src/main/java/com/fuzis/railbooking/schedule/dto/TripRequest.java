package com.fuzis.railbooking.schedule.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "Рейс")
public class TripRequest {

  @Schema(description = "Идентификатор маршрута")
  @NotNull
  @Positive
  private Long routeId;

  @Schema(description = "Идентификатор состава")
  @NotNull
  @Positive
  private Long trainId;

  @Schema(description = "Дата и время отправления с часовым поясом")
  @NotNull
  private OffsetDateTime departure;

  @Schema(description = "Дата и время прибытия с часовым поясом")
  @NotNull
  private OffsetDateTime arrival;
}
