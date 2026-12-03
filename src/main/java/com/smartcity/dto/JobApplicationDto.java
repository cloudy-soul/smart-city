package com.smartcity.dto;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import com.smartcity.enums.ApplicationStatus;

/** Request/response body for JobApplication. References are ids. */
public record JobApplicationDto(
        Long id,
        @NotNull Instant applicationDate,
        @Positive Long jobId,
        @Positive Long cVId,
        @Positive Long userId,
        @Size(max = 2000) String coverNote,
        ApplicationStatus status,
        boolean sampleSubmission,
        @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
        String applicantName) {
}
