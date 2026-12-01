package com.smartcity.dto;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;

/** Request/response body for SportEvent. References are ids. */
public record SportEventDto(
        Long id,
        @NotBlank @Size(max = 255) String title,
        @NotNull @Size(max = 255) String description,
        LocalDateTime eventDate,
        @NotNull Double ticketPrice,
        @Positive Long venueId,
        @Positive Long slotId,
        Integer ticketCapacity,
        Integer availableTickets) {
}
