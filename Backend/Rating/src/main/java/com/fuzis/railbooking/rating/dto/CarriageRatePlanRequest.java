package com.fuzis.railbooking.rating.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Назначение тарифного плана вагону")
public class CarriageRatePlanRequest {
    @NotNull
    @Positive
    @Schema(description = "Идентификатор тарифного плана", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer ratePlanId;
}
