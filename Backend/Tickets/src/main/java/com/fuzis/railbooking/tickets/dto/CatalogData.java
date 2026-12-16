package com.fuzis.railbooking.tickets.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

public class CatalogData {

  @Getter
  @Setter
  @Schema(description = "Рейс расписания")
  public static class Trip {

    @Schema(description = "Состояние публикации расписания")
    private String status;

    @Schema(description = "Идентификатор записи каталога")
    private Long id;

    @Schema(description = "Идентификатор маршрута")
    private Long routeId;

    @Schema(description = "Идентификатор состава")
    private Long trainId;

    @Schema(description = "Время отправления с часовым поясом")
    private OffsetDateTime departure;

    @Schema(description = "Время прибытия с часовым поясом")
    private OffsetDateTime arrival;
  }

  @Getter
  @Setter
  @Schema(description = "Вагон состава")
  public static class Carriage {

    @Schema(description = "Идентификатор записи каталога")
    private Long id;

    @Schema(description = "Идентификатор состава")
    private Long trainId;

    @Schema(description = "Номер вагона в составе")
    private Integer number;

    @Schema(description = "Количество мест в вагоне")
    private Integer seatCount;

    @Schema(description = "Идентификатор типа билета")
    private Integer ticketTypeId;
  }
}
