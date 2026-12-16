package com.fuzis.railbooking.booking.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;


@Schema(description = "Запрос на пакетную проверку доступности билетов")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class BatchAvailabilityRequest {
 @NotEmpty @Size(max = 200) @Schema(description = "Список уникальных идентификаторов билетов, не более 200", requiredMode = Schema.RequiredMode.REQUIRED) private List<@NotNull UUID> ticketIds;
}
