package com.fuzis.railbooking.clients.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "AvailabilityRequest: модель данных API")
public class AvailabilityRequest {
    @NotNull
    @Schema(description = "Идентификатор билета, доступность которого требуется проверить.")
    private UUID ticketId;

}
