package com.smartcity.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;

/** Request/response body for Students. References are ids. */
public record StudentsDto(
        Long id,
        @NotNull @Positive Long studentID,
        @Positive Long CVId,
        @Positive Long educationalInstitutionId,
        List<@NotNull @Positive Long> cvsIds) {
}
