package com.fuzis.railbooking.fleet.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "Состав")
public class TrainRequest {

  @Schema(description = "Номер")
  @NotBlank
  @Size(max = 30)
  private String number;

  @Schema(description = "Идентификатор депо")
  @NotNull
  @Positive
  private Long depotId;
}
