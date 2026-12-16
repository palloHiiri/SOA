package com.fuzis.railbooking.fleet.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "Вагон")
public class CarriageRequest {

  @Schema(description = "Идентификатор состава")
  @NotNull
  @Positive
  private Long trainId;

  @Schema(description = "Номер")
  @NotNull
  @Positive
  private Integer number;

  @Schema(description = "Количество мест (1–200)")
  @NotNull
  @Min(1)
  @Max(200)
  private Integer seatCount;

  @Schema(description = "Идентификатор типа билета Tickets")
  @NotNull
  @Positive
  private Integer ticketTypeId;
}
