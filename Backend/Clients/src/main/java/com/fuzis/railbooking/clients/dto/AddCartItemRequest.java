package com.fuzis.railbooking.clients.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.UUID;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "AddCartItemRequest: модель данных API")
public class AddCartItemRequest {
    @NotNull
    @Schema(description = "Идентификатор билета, который требуется добавить в корзину.")
    private UUID ticketId;

    @NotNull @Positive
    @Schema(description = "Идентификатор пассажира, для которого приобретается билет.")
    private Long passengerId;

}
