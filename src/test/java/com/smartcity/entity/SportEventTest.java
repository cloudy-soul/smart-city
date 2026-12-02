package com.smartcity.entity;

import static org.junit.jupiter.api.Assertions.*;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

class SportEventTest {

    private static SportEvent sample() {
        return new SportEvent("sample", "sample", LocalDateTime.of(2024, 1, 15, 10, 30), 1.0, new Venue("sample", "sample", 1.0, 1.0, "sample", new City("sample", "sample", "sample", 1.0, 1.0), "sample", 1));
    }

    @Test
    void constructsValidInstance() {
        SportEvent o = sample();
        assertNotNull(o);
    }

    @Test
    void titleIsStoredByConstructor() {
        SportEvent o = sample();
        assertEquals("sample", o.getTitle());
    }

    @Test
    void descriptionIsStoredByConstructor() {
        SportEvent o = sample();
        assertEquals("sample", o.getDescription());
    }

    @Test
    void eventDateIsStoredByConstructor() {
        SportEvent o = sample();
        assertEquals(LocalDateTime.of(2024, 1, 15, 10, 30), o.getEventDate());
    }

    @Test
    void ticketPriceIsStoredByConstructor() {
        SportEvent o = sample();
        assertEquals(1.0, o.getTicketPrice(), 1e-9);
    }

    @Test
    void setTitleUpdatesValue() {
        SportEvent o = sample();
        o.setTitle("other");
        assertEquals("other", o.getTitle());
    }

    @Test
    void setDescriptionUpdatesValue() {
        SportEvent o = sample();
        o.setDescription("other");
        assertEquals("other", o.getDescription());
    }

    @Test
    void setEventDateUpdatesValue() {
        SportEvent o = sample();
        o.setEventDate(LocalDateTime.of(2024, 2, 20, 11, 45));
        assertEquals(LocalDateTime.of(2024, 2, 20, 11, 45), o.getEventDate());
    }

    @Test
    void setTicketPriceUpdatesValue() {
        SportEvent o = sample();
        o.setTicketPrice(2.0);
        assertEquals(2.0, o.getTicketPrice(), 1e-9);
    }

    @Test
    void titleRejects_not_blank() {
        SportEvent o = sample();
        o.setTitle("");
        Validator v = Validation.buildDefaultValidatorFactory().getValidator();
        assertFalse(v.validate(o).isEmpty());
    }
    @Test
    void ticketOperationsPreserveCapacityOnFailure() {
        SportEvent event = sample();
        var venue = event.getVenue();
        venue.setCapacity(4);
        var slot = new VenueSlot(venue, event.getEventDate(), event.getEventDate().plusHours(2));
        event.schedule(slot, null, null, 1.0, 4);
        event.reserveTickets(2);

        assertThrows(IllegalArgumentException.class, () -> event.setTicketCapacity(1));
        assertThrows(IllegalArgumentException.class, () -> event.setTicketCapacity(5));
        var otherSlot = new VenueSlot(venue, event.getEventDate().plusDays(1), event.getEventDate().plusDays(1).plusHours(2));
        assertThrows(IllegalArgumentException.class, () -> event.schedule(otherSlot, null, null, 1.0, 4));
        assertSame(slot, event.getSlot());
        assertThrows(IllegalArgumentException.class, () -> event.reserveTickets(-1));
        assertThrows(SportEvent.CapacityConflict.class, () -> event.reserveTickets(3));
        assertThrows(SportEvent.CapacityConflict.class, () -> event.releaseTickets(3));
        assertEquals(2, event.getReservedTickets());

        event.releaseTickets(2);
        assertEquals(4, event.availableTickets());
    }
    @Test
    void unscheduledEventCannotOpenTicketInventory() {
        SportEvent event = sample();
        assertThrows(IllegalArgumentException.class, () -> event.setTicketCapacity(1));
        assertEquals(0, event.availableTickets());
    }
}
