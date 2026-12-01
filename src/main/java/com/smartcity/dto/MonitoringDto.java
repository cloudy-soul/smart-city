package com.smartcity.dto;

import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;

/** Request/response body for Monitoring. References are ids. */
public record MonitoringDto(
        Long id,
        @NotNull @Size(max = 255) String recordType,
        @NotNull @Size(max = 255) String source,
        @NotNull @Size(max = 255) String status,
        @NotNull Instant timestamp) {
}
