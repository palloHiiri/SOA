package com.fuzis.railbooking.tickets.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "TicketTypeResponse: модель данных API")
public class TicketTypeResponse {
    @Schema(description = "Уникальный идентификатор типа билета.")
    private Integer ticketTypeId;

    @Schema(description = "Системный код типа билета.")
    private String code;

    @Schema(description = "Название типа билета.")
    private String name;

}
