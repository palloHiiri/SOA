package com.fuzis.railbooking.orders.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
@Schema(description = "Состояние заказа текущего клиента")
public class OrderResponse {
    @Schema(description = "Идентификатор заказа") private UUID orderId;
    @Schema(description = "Текущий статус заказа") private String status;
    @Schema(description = "Статус формирования и доставки билетов") private String fulfillmentStatus;
    @Schema(description = "Итоговая стоимость заказа") private BigDecimal totalAmount;
    @Schema(description = "Код валюты итоговой стоимости") private String currencyCode;
    @Schema(description = "Дата и время создания заказа") private OffsetDateTime createdAt;
    @Schema(description = "Дата и время последнего изменения заказа") private OffsetDateTime updatedAt;
    @Schema(description = "Код ошибки при неуспешном оформлении") private String failureCode;
    @Schema(description = "Описание причины неуспешного оформления") private String failureDescription;
    @Schema(description = "Идентификатор платёжной сессии после успешного бронирования; null, пока сессия не создана")
    private UUID paymentSessionId;
    @Schema(description = "Безопасные сведения о билетах заказа без персональных данных")
    private List<OrderItemResponse> items;
}
