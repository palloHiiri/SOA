package com.fuzis.railbooking.schedule.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Schema(description = "Станция")
public class StationRequest {

  @Schema(description = "Название")
  @NotBlank
  @Size(max = 120)
  private String name;

  @Schema(description = "Город")
  @NotBlank
  @Size(max = 120)
  private String city;
}
