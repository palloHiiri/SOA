package com.fuzis.railbooking.payments.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
@Schema(description = "Информация о платёжной сессии")
public class PaymentSessionResponse {
    @Schema(description = "Идентификатор платёжной сессии")
    private UUID paymentSessionId;
    @Schema(description = "Идентификатор заказа")
    private UUID orderId;
    @Schema(description = "Сумма заказа")
    private BigDecimal amount;
    @Schema(description = "Код валюты ISO 4217", example = "EUR")
    private String currencyCode;
    @Schema(description = "Состояние платёжной сессии", example = "OPEN")
    private String status;
    @Schema(description = "Время окончания действия сессии")
    private OffsetDateTime expiresAt;
    @Schema(description = "Результат последней идемпотентной попытки, если запрос был выполнен через симулятор")
    private String attemptStatus;
}
