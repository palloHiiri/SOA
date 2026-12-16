package com.fuzis.railbooking.clients.dto;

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
@Schema(description = "UpdatePassengerRequest: модель данных API")
public class UpdatePassengerRequest {
    @Size(min = 1, max = 100) @Pattern(regexp = "^[\\p{L}\\p{M}]+(?:[ '’.-][\\p{L}\\p{M}]+)*$")
    @Schema(description = "Новое имя пассажира; если не указано, сохраняется текущее.")
    private String firstName;

    @Size(min = 1, max = 100) @Pattern(regexp = "^[\\p{L}\\p{M}]+(?:[ '’.-][\\p{L}\\p{M}]+)*$")
    @Schema(description = "Новая фамилия пассажира; если не указана, сохраняется текущая.")
    private String lastName;

    @Schema(description = "Признак отсутствия отчества; null означает не менять значение.")
    private Boolean hasNoPatronymic;

    @Size(min = 1, max = 100) @Pattern(regexp = "^[\\p{L}\\p{M}]+(?:[ '’.-][\\p{L}\\p{M}]+)*$")
    @Schema(description = "Новое отчество пассажира; null означает не менять значение.")
    private String patronymic;

    @PastOrPresent
    @Schema(description = "Новая дата рождения; не может быть в будущем.")
    private LocalDate dateOfBirth;

    @Positive
    @Schema(description = "Идентификатор новой льготной категории.")
    private Integer benefitId;

    @Schema(description = "Если true, удалить назначенную льготную категорию.")
    private Boolean clearBenefit;

}
