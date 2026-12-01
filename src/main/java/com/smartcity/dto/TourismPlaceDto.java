package com.smartcity.dto;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Request/response body for TourismPlace. References are ids. */
public record TourismPlaceDto(
        Long id,
        @NotBlank @Size(max = 255) String name,
        @NotNull @Size(max = 255) String description,
        @NotNull Double latitude,
        @NotNull Double longitude,
        @NotNull @Size(max = 255) String address,
        @NotNull @Positive Long cityId,
        @NotNull @Size(max = 255) String category,
        @NotNull @Size(max = 255) String openingHours,
        @NotNull Double rating) {
}
