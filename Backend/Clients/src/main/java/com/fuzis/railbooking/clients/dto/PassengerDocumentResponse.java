package com.fuzis.railbooking.clients.dto;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "PassengerDocumentResponse: модель данных API")
public class PassengerDocumentResponse {
    @Schema(description = "Идентификатор типа документа.")
    private Integer documentTypeId;

    @Schema(description = "Системный код типа документа.")
    private String documentTypeCode;

    @Schema(description = "Название типа документа.")
    private String documentTypeName;

    @Schema(description = "Данные документа в формате JSON.")
    private JsonNode documentData;

}
