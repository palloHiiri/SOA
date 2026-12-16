package com.fuzis.railbooking.rating.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Текущая версия тарифного плана")
public class RatePlanResponse {
    @Schema(description = "Идентификатор тарифного плана")
    private Integer ratePlanId;
    @Schema(description = "Название тарифного плана")
    private String name;
    @Schema(description = "Базовая стоимость")
    private BigDecimal basePrice;
    @Schema(description = "Коэффициенты по типам билетов")
    private Map<String, BigDecimal> ticketTypePricing;
    @Schema(description = "Коэффициенты по льготам")
    private Map<String, BigDecimal> benefitTypePricing;
    @Schema(description = "Номер текущей версии")
    private Integer versionNumber;
    @Schema(description = "Дата создания")
    private OffsetDateTime createdAt;
    @Schema(description = "Дата последнего изменения")
    private OffsetDateTime updatedAt;
}
