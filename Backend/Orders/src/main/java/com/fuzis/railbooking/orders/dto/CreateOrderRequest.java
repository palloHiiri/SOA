package com.fuzis.railbooking.orders.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter @Setter @NoArgsConstructor
@Schema(description = "Запрос на оформление заказа из выбранных элементов корзины")
public class CreateOrderRequest {
    @NotEmpty @Size(max = 100) @Schema(description = "Идентификаторы элементов корзины", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<@NotNull UUID> cartItemIds;
}
