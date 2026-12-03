package com.smartcity.dto;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import jakarta.validation.constraints.Size;

/** Request/response body for Job. References are ids. */
public record JobDto(
        Long id,
        @NotBlank @Size(max = 255) String title,
        @NotNull @Size(max = 255) String description,
        @NotNull @Size(max = 255) String industry,
        @NotNull @Size(max = 255) String employmentType,
        @NotNull Double salary,
        @Positive Long companyId,
        LocalDate applicationDeadline,
        @Size(max = 2000) String requirements,
        @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.WRITE_ONLY)
        @Positive Long employerId,
        @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
        boolean closed) {
}
