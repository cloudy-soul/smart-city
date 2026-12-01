package com.smartcity.dto;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;

public record VenueSlotDto(Long id, @NotNull @Positive Long venueId,
                           @NotNull LocalDateTime startsAt, @NotNull LocalDateTime endsAt) {
}
