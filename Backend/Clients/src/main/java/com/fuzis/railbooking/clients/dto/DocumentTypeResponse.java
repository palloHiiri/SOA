package com.fuzis.railbooking.clients.dto;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Тип документа и JSON Schema для построения формы его реквизитов")
public class DocumentTypeResponse {
    @Schema(description = "Уникальный идентификатор типа документа")
    private Integer id;

    @Schema(description = "Системный код типа документа")
    private String code;

    @Schema(description = "Название типа документа")
    private String name;

    @Schema(description = "JSON Schema Draft 2020-12, по которой сервер проверяет documentData")
    private JsonNode schema;
}
