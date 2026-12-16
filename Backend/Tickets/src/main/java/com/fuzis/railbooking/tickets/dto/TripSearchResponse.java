package com.fuzis.railbooking.tickets.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
@Schema(
  description = "Рейс и выпущенные для него билеты; доступность и цена проверяются Booking и Rating"
)
public class TripSearchResponse {

  @Schema(description = "Расписание рейса")
  private CatalogData.Trip trip;

  @Schema(description = "Билеты на полный маршрут")
  private List<TicketResponse> tickets;
}
