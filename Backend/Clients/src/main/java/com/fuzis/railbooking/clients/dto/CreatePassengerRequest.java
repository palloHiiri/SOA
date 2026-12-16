package com.fuzis.railbooking.clients.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "CreatePassengerRequest: модель данных API")
public class CreatePassengerRequest {
    @NotBlank @Size(max = 100) @Pattern(regexp = "^[\\p{L}\\p{M}]+(?:[ '’.-][\\p{L}\\p{M}]+)*$")
    @Schema(description = "Имя пассажира.")
    private String firstName;

    @NotBlank @Size(max = 100) @Pattern(regexp = "^[\\p{L}\\p{M}]+(?:[ '’.-][\\p{L}\\p{M}]+)*$")
    @Schema(description = "Фамилия пассажира.")
    private String lastName;

    @Schema(description = "Признак отсутствия отчества у пассажира.")
    private boolean hasNoPatronymic;

    @Size(max = 100) @Pattern(regexp = "^[\\p{L}\\p{M}]+(?:[ '’.-][\\p{L}\\p{M}]+)*$")
    @Schema(description = "Отчество пассажира; должно отсутствовать, если hasNoPatronymic равно true.")
    private String patronymic;

    @NotNull @PastOrPresent
    @Schema(description = "Дата рождения пассажира; не может быть в будущем.")
    private LocalDate dateOfBirth;

    @Positive
    @Schema(description = "Идентификатор льготной категории пассажира.")
    private Integer benefitId;

    @NotNull @Valid
    @Schema(description = "Документ, удостоверяющий личность пассажира.")
    private PassengerDocumentRequest document;

}
