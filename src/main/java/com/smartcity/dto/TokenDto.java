package com.smartcity.dto;

import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;

/** Request/response body for Token. References are ids. */
public record TokenDto(
        Long id,
        @NotNull Instant creationDate,
        @NotNull Instant expirationDateTime,
        @NotNull @Size(max = 255) String tokenValue) {
}
