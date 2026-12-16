package com.fuzis.railbooking.rating.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Данные билета, полученные из Tickets Service")
public class TicketData {
    @Schema(description = "Идентификатор билета")
    private UUID ticketId;
    @Schema(description = "Идентификатор вагона")
    private Long carriageId;
    @Schema(description = "Код типа билета")
    private String ticketTypeCode;
}
