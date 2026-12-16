package com.fuzis.railbooking.clients.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "BenefitTypeResponse: модель данных API")
public class BenefitTypeResponse {
    @Schema(description = "Уникальный идентификатор льготной категории.")
    private Integer id;

    @Schema(description = "Системный код льготной категории.")
    private String code;

    @Schema(description = "Название льготной категории.")
    private String name;

    @Schema(description = "Описание льготной категории.")
    private String description;

}
