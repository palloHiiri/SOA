package com.fuzis.railbooking.fleet.dto;

import com.fuzis.railbooking.fleet.entity.Depot;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
@Schema(description = "Депо")
public class DepotResponse {

  @Schema(description = "Идентификатор")
  private Long id;

  @Schema(description = "Название")
  private String name;

  @Schema(description = "Город")
  private String city;

  public static DepotResponse from(Depot value) {
    return new DepotResponse(value.getId(), value.getName(), value.getCity());
  }
}
