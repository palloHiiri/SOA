package com.fuzis.railbooking.booking.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.Data;
import java.util.List;
import java.util.UUID;


@Schema(description = "Результат пакетной проверки доступности билетов")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class BatchAvailabilityResponse {
 @Schema(description = "Результаты проверки по каждому билету") private List<AvailabilityItem> results;
}
