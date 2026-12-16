package com.fuzis.railbooking.booking.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.UUID;

@Schema(description = "Результат проверки доступности отдельного билета")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AvailabilityItem {
 @Schema(description = "Идентификатор билета") private UUID ticketId;
 @Schema(description = "Существует ли билет в сервисе билетов") private boolean exists;
 @Schema(description = "Текущее состояние бронирования: FREE, LOCKED или BOOKED") private String bookingState;
 @Schema(description = "Доступен ли билет для бронирования") private boolean available;
}
