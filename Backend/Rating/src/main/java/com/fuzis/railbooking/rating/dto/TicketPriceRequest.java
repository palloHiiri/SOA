package com.fuzis.railbooking.rating.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Запрос на расчёт стоимости одного билета")
public class TicketPriceRequest {
    @NotNull
    @Schema(description = "Идентификатор билета", requiredMode = Schema.RequiredMode.REQUIRED)
    private UUID ticketId;

    @Schema(description = "Код льготы пассажира. Если не указан, коэффициент равен 1")
    @Size(max = 50)
    private String benefitType;
}
