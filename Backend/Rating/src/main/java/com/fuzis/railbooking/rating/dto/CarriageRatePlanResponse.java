package com.fuzis.railbooking.rating.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Назначенный вагону тарифный план")
public class CarriageRatePlanResponse {
    @Schema(description = "Идентификатор вагона")
    private Long carriageId;
    @Schema(description = "Идентификатор тарифного плана")
    private Integer ratePlanId;
    @Schema(description = "Название тарифного плана")
    private String ratePlanName;
    @Schema(description = "Дата назначения тарифа")
    private OffsetDateTime createdAt;
    @Schema(description = "Дата последнего изменения назначения")
    private OffsetDateTime updatedAt;
}
