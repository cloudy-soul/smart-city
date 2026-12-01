package com.smartcity.dto;

import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Request/response body for Company. References are ids. */
public record CompanyDto(
        Long id,
        @NotBlank @Size(max = 255) String name,
        @NotBlank @Size(max = 255) String title,
        @NotNull @Size(max = 255) String description,
        @NotNull @Size(max = 255) String country,
        @NotNull @Size(max = 255) String city,
        @NotNull @Size(max = 255) String region,
        @NotNull @Size(max = 255) String address,
        @NotBlank @Size(max = 255) String phone,
        @NotBlank @Size(max = 255) String email,
        @NotNull @Size(max = 255) String tax,
        @NotNull @Size(max = 255) String domainName,
        Double latitude,
        Double longitude) {
}
