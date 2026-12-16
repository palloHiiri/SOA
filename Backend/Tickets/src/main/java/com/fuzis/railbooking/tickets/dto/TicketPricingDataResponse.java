package com.fuzis.railbooking.tickets.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Данные билета для тарификации и отображения позиции заказа")
public class TicketPricingDataResponse {
    @Schema(description = "Идентификатор билета")
    private UUID ticketId;

    @Schema(description = "Идентификатор вагона")
    private Long carriageId;

    @Schema(description = "Код типа билета")
    private String ticketTypeCode;

    @Schema(description = "Идентификатор рейса")
    private Long tripId;

    @Schema(description = "Номер места в вагоне")
    private Integer carriageSeatId;

    @Schema(description = "Название типа билета")
    private String ticketTypeName;
}
