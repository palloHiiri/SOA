package com.fuzis.railbooking.common.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "ApiFieldError: модель данных API")
public class ApiFieldError {
    @Schema(description = "Имя поля запроса, в котором обнаружена ошибка.")
    private String field;

    @Schema(description = "Понятное описание ошибки валидации поля.")
    private String message;

}
