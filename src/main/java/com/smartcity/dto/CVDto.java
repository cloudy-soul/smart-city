package com.smartcity.dto;

import jakarta.validation.constraints.Size;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;

/** Request/response body for CV. References are ids. */
public record CVDto(
        Long id,
        @NotBlank @Size(max = 255) String title,
        @NotNull @Size(max = 255) String description,
        @NotNull Instant lastUpdate,
        @NotNull @Size(max = 255) String fileType,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) @NotNull @Size(max = 255) String storageServer,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) @NotNull @Size(max = 255) String storagePath,
        @NotNull @Size(max = 255) String fileName,
        @NotNull @Size(max = 255) String fileExtension) {
}
