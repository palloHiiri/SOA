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
@Schema(description = "Архивная версия тарифного плана")
public class RatePlanVersionResponse {
    @Schema(description = "Идентификатор архивной записи")
    private Integer versionId;
    @Schema(description = "Идентификатор тарифного плана")
    private Integer ratePlanId;
    @Schema(description = "Номер сохранённой версии")
    private Integer versionNumber;
    @Schema(description = "Название тарифного плана в этой версии")
    private String name;
    @Schema(description = "Базовая стоимость в этой версии")
    private BigDecimal basePrice;
    @Schema(description = "Коэффициенты типов билетов")
    private Map<String, BigDecimal> ticketTypePricing;
    @Schema(description = "Коэффициенты льгот")
    private Map<String, BigDecimal> benefitTypePricing;
    @Schema(description = "Дата создания тарифного плана")
    private OffsetDateTime createdAt;
    @Schema(description = "Дата изменения тарифного плана до архивирования")
    private OffsetDateTime updatedAt;
    @Schema(description = "Keycloak Subject пользователя, изменившего тариф")
    private String changedBy;
    @Schema(description = "Дата архивирования версии")
    private OffsetDateTime changedAt;
}
