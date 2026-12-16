package com.fuzis.railbooking.payments.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
@Schema(description = "Запрос на создание тестовой платёжной попытки")
public class PaymentAttemptRequest {
    @NotBlank
    @Pattern(regexp = "SUCCESS|FAILURE")
    @Schema(description = "Результат имитации: SUCCESS — платёж выполнен, FAILURE — платёж отклонён", example = "SUCCESS")
    private String outcome;
}
