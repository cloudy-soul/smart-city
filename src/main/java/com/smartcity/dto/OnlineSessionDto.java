package com.smartcity.dto;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;

/** Request/response body for OnlineSession. References are ids. */
public record OnlineSessionDto(
        Long id,
        @NotNull Instant timeStamp,
        @NotNull Boolean authenticated,
        @NotNull @Positive Long tokenId) {
}
