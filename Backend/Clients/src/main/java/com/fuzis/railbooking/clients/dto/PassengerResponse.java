package com.fuzis.railbooking.clients.dto;

import java.time.LocalDate;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "PassengerResponse: модель данных API")
public class PassengerResponse {
    @Schema(description = "Уникальный идентификатор пассажира.")
    private Long id;

    @Schema(description = "Имя пассажира.")
    private String firstName;

    @Schema(description = "Фамилия пассажира.")
    private String lastName;

    @Schema(description = "Признак отсутствия отчества у пассажира.")
    private boolean hasNoPatronymic;

    @Schema(description = "Отчество пассажира, если оно есть.")
    private String patronymic;

    @Schema(description = "Дата рождения пассажира.")
    private LocalDate dateOfBirth;

    @Schema(description = "Идентификатор льготной категории; null, если льгота не назначена.")
    private Integer benefitId;

    @Schema(description = "Дата и время создания записи пассажира.")
    private String createdAt;

    @Schema(description = "Дата и время последнего изменения записи пассажира.")
    private String updatedAt;

}
