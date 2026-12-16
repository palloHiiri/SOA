package com.fuzis.railbooking.orders.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
@Schema(description = "Безопасная сводка позиции заказа без персональных и документных данных пассажира")
public class OrderItemResponse {
    @Schema(description = "Идентификатор билета") private UUID ticketId;
    @Schema(description = "Идентификатор рейса") private Long tripId;
    @Schema(description = "Идентификатор вагона") private Long carriageId;
    @Schema(description = "Номер места в вагоне") private Integer carriageSeatId;
    @Schema(description = "Системный код типа билета") private String ticketTypeCode;
    @Schema(description = "Название типа билета") private String ticketTypeName;
    @Schema(description = "Стоимость позиции заказа") private BigDecimal price;
    @Schema(description = "Код валюты ISO 4217") private String currencyCode;
}
