package com.fuzis.railbooking.clients.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "PatchClientRequest: модель данных API")
public class PatchClientRequest {
    @Size(max = 32) @Pattern(regexp = "^\\+?[0-9][0-9 ()-]{5,30}[0-9]$", message = "must be a valid phone number")
    @Schema(description = "Новый номер телефона клиента в международном или локальном формате.")
    private String phone;

}
