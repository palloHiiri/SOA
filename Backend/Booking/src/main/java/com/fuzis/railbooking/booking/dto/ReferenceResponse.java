package com.fuzis.railbooking.booking.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.Data;

@Schema(description = "Элемент справочника бронирования")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReferenceResponse {
 @Schema(description = "Идентификатор элемента справочника") private Integer id;
 @Schema(description = "Системный код") private String code;
 @Schema(description = "Наименование на русском языке") private String name;
}
