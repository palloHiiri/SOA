package com.fuzis.railbooking.tickets.dto;

import java.time.OffsetDateTime;
import java.util.UUID;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "TicketResponse: модель данных API")
public class TicketResponse {
    @Schema(description = "Уникальный идентификатор билета.")
    private UUID ticketId;

    @Schema(description = "Идентификатор рейса.")
    private Long tripId;

    @Schema(description = "Идентификатор вагона.")
    private Long carriageId;

    @Schema(description = "Номер места в вагоне.")
    private Integer carriageSeatId;

    @Schema(description = "Тип билета (класс обслуживания).")
    private TicketTypeResponse ticketType;

    @Schema(description = "Дата и время создания записи билета.")
    private OffsetDateTime createdAt;

}
