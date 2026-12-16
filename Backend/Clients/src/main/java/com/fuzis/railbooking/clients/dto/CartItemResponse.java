package com.fuzis.railbooking.clients.dto;

import java.time.OffsetDateTime;
import java.util.UUID;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "CartItemResponse: модель данных API")
public class CartItemResponse {
    @Schema(description = "Идентификатор записи корзины.")
    private UUID cartItemId;

    @Schema(description = "Идентификатор билета.")
    private UUID ticketId;

    @Schema(description = "Идентификатор пассажира.")
    private Long passengerId;

    @Schema(description = "Дата и время добавления билета в корзину.")
    private OffsetDateTime createdAt;

}
