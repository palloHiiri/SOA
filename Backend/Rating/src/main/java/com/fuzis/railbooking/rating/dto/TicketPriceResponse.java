package com.fuzis.railbooking.rating.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Результат расчёта стоимости билета")
public class TicketPriceResponse {
    @Schema(description = "Идентификатор билета")
    private UUID ticketId;
    @Schema(description = "Базовая стоимость")
    private BigDecimal basePrice;
    @Schema(description = "Коэффициент типа билета")
    private BigDecimal ticketTypeCoefficient;
    @Schema(description = "Коэффициент льготы")
    private BigDecimal benefitTypeCoefficient;
    @Schema(description = "Итоговая стоимость с округлением по валюте")
    private BigDecimal finalPrice;
    @Schema(description = "Код валюты")
    private String currency;
    @Schema(description = "Идентификатор тарифного плана")
    private Integer ratePlanId;
    @Schema(description = "Версия тарифного плана, по которой выполнен расчёт")
    private Integer ratePlanVersion;
}
