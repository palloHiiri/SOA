package com.fuzis.railbooking.rating.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Запрос на массовый расчёт стоимости билетов")
public class TicketPriceBulkRequest {
    @NotEmpty
    @Size(max = 100)
    @Valid
    @Schema(description = "Билеты для расчёта, не более 100", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<@jakarta.validation.constraints.NotNull TicketPriceRequest> items;
}
