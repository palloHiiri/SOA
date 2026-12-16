package com.fuzis.railbooking.rating.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Параметры тарифного плана")
public class RatePlanRequest {
    @NotBlank
    @Size(max = 150)
    @Schema(description = "Название тарифного плана", requiredMode = Schema.RequiredMode.REQUIRED)
    private String name;

    @NotNull
    @DecimalMin("0.00")
    @Schema(description = "Базовая стоимость", requiredMode = Schema.RequiredMode.REQUIRED)
    private BigDecimal basePrice;

    @NotNull
    @Schema(description = "Коэффициенты по кодам типов билетов", requiredMode = Schema.RequiredMode.REQUIRED)
    private Map<String, BigDecimal> ticketTypePricing;

    @NotNull
    @Schema(description = "Коэффициенты по кодам льгот", requiredMode = Schema.RequiredMode.REQUIRED)
    private Map<String, BigDecimal> benefitTypePricing;
}
