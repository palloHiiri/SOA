package com.fuzis.railbooking.rating.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Результат массового расчёта стоимости")
public class TicketPriceBulkResponse {
    @Schema(description = "Код валюты")
    private String currency;
    @Schema(description = "Результаты расчёта по билетам")
    private List<TicketPriceResponse> items;
    @Schema(description = "Сумма стоимости всех билетов")
    private BigDecimal totalPrice;
}
