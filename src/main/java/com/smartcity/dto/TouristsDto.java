package com.smartcity.dto;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotNull;

/** Request/response body for Tourists. References are ids. */
public record TouristsDto(
        Long id,
        @NotNull @Positive Long touristID,
        @NotNull @Size(max = 255) String preferredLanguage,
        @NotNull @Size(max = 255) String travelPurpose) {
}
