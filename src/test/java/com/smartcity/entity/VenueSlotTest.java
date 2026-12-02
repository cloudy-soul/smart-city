package com.smartcity.entity;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VenueSlotTest {
    @Test
    void rejectsInvalidIntervalsWithoutChangingTheSchedule() {
        var venue = new Venue("Court", "", 0, 0, "", new City("Casablanca", "Morocco", "", 0, 0), "Court", 4);
        var startsAt = LocalDateTime.of(2099, 1, 1, 10, 0);
        var endsAt = startsAt.plusHours(1);
        var slot = new VenueSlot(venue, startsAt, endsAt);

        assertThrows(IllegalArgumentException.class, () -> new VenueSlot(venue, startsAt, startsAt));
        assertThrows(IllegalArgumentException.class, () -> slot.schedule(venue, endsAt, startsAt));
        assertThrows(IllegalArgumentException.class, () -> slot.schedule(null, startsAt, endsAt));
        assertEquals(startsAt, slot.getStartsAt());
        assertEquals(endsAt, slot.getEndsAt());
        assertSame(venue, slot.getVenue());
    }
}
