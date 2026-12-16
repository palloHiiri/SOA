package com.fuzis.railbooking.booking.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.Data;
import java.util.List;
import java.util.UUID;

@Schema(description = "Ответ сервиса билетов со списком существующих билетов")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TicketBatchCheckResponse {
 @Schema(description = "Идентификаторы найденных билетов") private List<UUID> existingTicketIds;
}
