package com.fuzis.railbooking.clients.dto;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "PassengerDocumentRequest: модель данных API")
public class PassengerDocumentRequest {
    @NotNull @Positive
    @Schema(description = "Идентификатор типа документа.")
    private Integer documentTypeId;

    @NotNull
    @Schema(description = "Данные документа в формате JSON; структура проверяется по схеме выбранного типа.")
    private JsonNode documentData;

}
