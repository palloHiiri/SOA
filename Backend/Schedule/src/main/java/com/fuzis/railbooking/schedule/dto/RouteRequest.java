package com.fuzis.railbooking.schedule.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "Маршрут")
public class RouteRequest {

  @Schema(description = "Название")
  @NotBlank
  @Size(max = 120)
  private String name;

  @Schema(description = "Станция отправления")
  @NotNull
  @Positive
  private Long originId;

  @Schema(description = "Станция прибытия")
  @NotNull
  @Positive
  private Long destinationId;
}
