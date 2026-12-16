package com.fuzis.railbooking.clients.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "ClientResponse: модель данных API")
public class ClientResponse {
    @Schema(description = "Уникальный идентификатор профиля клиента.")
    private Long id;

    @Schema(description = "Номер телефона клиента.")
    private String phone;

    @Schema(description = "Дата и время создания профиля.")
    private String createdAt;

    @Schema(description = "Дата и время последнего изменения профиля.")
    private String updatedAt;

}
