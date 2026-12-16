package com.fuzis.railbooking.booking.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import lombok.Data;

@Schema(description = "Запрос на проверку доступности одного билета")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AvailabilityRequest {
 @NotNull @Schema(description = "Идентификатор билета", example = "2d2b4b9c-7d53-4c0a-a9b5-c8b2e1e56d11", requiredMode = Schema.RequiredMode.REQUIRED) private UUID ticketId;
}
