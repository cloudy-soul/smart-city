package com.smartcity.dto;

import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Request/response body for City. References are ids. */
public record CityDto(
        Long id,
        @NotBlank @Size(max = 255) String name,
        @NotNull @Size(max = 255) String country,
        @NotNull @Size(max = 255) String description,
        @NotNull Double latitude,
        @NotNull Double longitude) {
}
