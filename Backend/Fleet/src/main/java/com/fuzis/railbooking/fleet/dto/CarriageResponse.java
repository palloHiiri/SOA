package com.fuzis.railbooking.fleet.dto;

import com.fuzis.railbooking.fleet.entity.Carriage;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
@Schema(description = "Вагон")
public class CarriageResponse {

  @Schema(description = "Идентификатор")
  private Long id;

  @Schema(description = "Идентификатор состава")
  private Long trainId;

  @Schema(description = "Номер")
  private Integer number;

  @Schema(description = "Количество мест (1–200)")
  private Integer seatCount;

  @Schema(description = "Идентификатор типа билета Tickets")
  private Integer ticketTypeId;

  public static CarriageResponse from(Carriage value) {
    return new CarriageResponse(
      value.getId(),
      value.getTrainId(),
      value.getNumber(),
      value.getSeatCount(),
      value.getTicketTypeId()
    );
  }
}
