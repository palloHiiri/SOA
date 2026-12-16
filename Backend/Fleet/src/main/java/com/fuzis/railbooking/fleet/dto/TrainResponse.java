package com.fuzis.railbooking.fleet.dto;

import com.fuzis.railbooking.fleet.entity.Train;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
@Schema(description = "Состав")
public class TrainResponse {

  @Schema(description = "Идентификатор")
  private Long id;

  @Schema(description = "Номер")
  private String number;

  @Schema(description = "Идентификатор депо")
  private Long depotId;

  public static TrainResponse from(Train value) {
    return new TrainResponse(
      value.getId(),
      value.getNumber(),
      value.getDepotId()
    );
  }
}
