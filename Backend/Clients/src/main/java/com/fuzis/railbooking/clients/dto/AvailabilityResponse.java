package com.fuzis.railbooking.clients.dto;

import java.util.UUID;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "AvailabilityResponse: модель данных API")
public class AvailabilityResponse {
    @Schema(description = "Идентификатор проверенного билета.")
    private UUID ticketId;

    @Schema(description = "Признак доступности билета для бронирования.")
    private boolean available;

    @Schema(description = "Признак существования билета в Tickets Service.")
    private boolean exists;

    @Schema(description = "Текущее состояние билета в Booking Service.")
    private String bookingState;

}
