package com.fuzis.railbooking.rating.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Валюта")
public class CurrencyResponse {
    @Schema(description = "Идентификатор валюты")
    private Integer currencyId;
    @Schema(description = "Код валюты ISO 4217")
    private String code;
    @Schema(description = "Название валюты")
    private String name;
    @Schema(description = "Символ валюты")
    private String symbol;
    @Schema(description = "Количество знаков после запятой")
    private Short minorUnits;
    @JsonProperty("default")
    @Schema(description = "Является ли валюта валютой по умолчанию")
    private boolean isDefault;
}
