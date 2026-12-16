package com.fuzis.railbooking.common.dto;

import java.util.List;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "ApiErrorResponse: модель данных API")
public class ApiErrorResponse {
    @Schema(description = "Общее описание ошибки, не раскрывающее внутренние детали базы данных.")
    private String message;

    @Schema(description = "Список ошибок отдельных полей запроса.")
    private List<ApiFieldError> errors;

}
