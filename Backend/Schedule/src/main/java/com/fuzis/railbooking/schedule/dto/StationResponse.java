package com.fuzis.railbooking.schedule.dto;

import com.fuzis.railbooking.schedule.entity.Station;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
@Schema(description = "Станция")
public class StationResponse {

  @Schema(description = "Идентификатор")
  private Long id;

  @Schema(description = "Название")
  private String name;

  @Schema(description = "Город")
  private String city;

  public static StationResponse from(Station value) {
    return new StationResponse(value.getId(), value.getName(), value.getCity());
  }
}
