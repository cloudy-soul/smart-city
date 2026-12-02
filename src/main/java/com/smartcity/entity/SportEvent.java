package com.smartcity.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.OneToOne;
import jakarta.validation.constraints.NotBlank;
import java.time.LocalDateTime;
import java.math.BigDecimal;

/**
 * SportEvent - generated from the UML diagram by diagram2app.
 */
@Entity
@Table(name = "sport_events")
public class SportEvent extends BaseEntity {

    @NotBlank
    @Column(nullable = false)
    private String title;
    @Column(nullable = false)
    private String description;
    @Column(nullable = false)
    private LocalDateTime eventDate;
    private double ticketPrice;
    @ManyToOne(optional = false)
    @JoinColumn(name = "venue_id", nullable = false)
    private Venue venue;

    @OneToOne
    @JoinColumn(name = "slot_id", unique = true)
    private VenueSlot slot;

    @Column(nullable = false)
    private int ticketCapacity;

    @Column(nullable = false)
    private int reservedTickets;

    public VenueSlot getSlot() { return slot; }
    public int getTicketCapacity() { return ticketCapacity; }
    public int getReservedTickets() { return reservedTickets; }
    public int availableTickets() { return ticketCapacity - reservedTickets; }

    public void schedule(VenueSlot newSlot, Venue unscheduledVenue, LocalDateTime unscheduledDate,
                         double price, int capacity) {
        validatePrice(price, newSlot);
        Venue scheduledVenue = newSlot == null ? unscheduledVenue : newSlot.getVenue();
        LocalDateTime scheduledDate = newSlot == null ? unscheduledDate : newSlot.getStartsAt();
        if (scheduledVenue == null || scheduledDate == null) {
            throw new IllegalArgumentException("Choose a venue slot or provide a venue and event date.");
        }
        validateCapacity(newSlot, capacity);
        if (reservedTickets > 0 && !sameSlot(newSlot)) {
            throw new IllegalArgumentException("Cancel active reservations before rescheduling the event.");
        }
        this.slot = newSlot;
        this.venue = scheduledVenue;
        this.eventDate = scheduledDate;
        this.ticketPrice = price;
        this.ticketCapacity = capacity;
    }

    public void setTicketCapacity(int ticketCapacity) {
        validateCapacity(slot, ticketCapacity);
        this.ticketCapacity = ticketCapacity;
    }

    private boolean sameSlot(VenueSlot candidate) {
        return slot == candidate || (slot != null && slot.getId() != null
                && candidate != null && slot.getId().equals(candidate.getId()));
    }

    private void validateCapacity(VenueSlot scheduledSlot, int capacity) {
        if (capacity < reservedTickets || (scheduledSlot == null && capacity != 0)
                || (scheduledSlot != null && capacity > scheduledSlot.getVenue().getCapacity())) {
            throw new IllegalArgumentException("Ticket capacity must accommodate existing reservations and fit the scheduled venue.");
        }
    }

    private static void validatePrice(double price, VenueSlot scheduledSlot) {
        if (!(price >= 0 && price <= 9999999999.99)) {
            throw new IllegalArgumentException("Enter a valid nonnegative ticket price.");
        }
        if (scheduledSlot != null && BigDecimal.valueOf(price).stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Enter a ticket price with at most two decimal places.");
        }
    }

    public void reserveTickets(int quantity) {
        requirePositiveQuantity(quantity);
        if (quantity > availableTickets()) {
            throw new CapacityConflict("Only " + availableTickets() + " tickets are available.");
        }
        reservedTickets += quantity;
    }

    public void releaseTickets(int quantity) {
        requirePositiveQuantity(quantity);
        if (quantity > reservedTickets) {
            throw new CapacityConflict("Cannot release more tickets than are reserved.");
        }
        reservedTickets -= quantity;
    }

    private static void requirePositiveQuantity(int quantity) {
        if (quantity < 1) {
            throw new IllegalArgumentException("Enter a positive ticket quantity.");
        }
    }

    public static class CapacityConflict extends RuntimeException {
        public CapacityConflict(String message) {
            super(message);
        }
    }

    protected SportEvent() {
    }

    public SportEvent(String title, String description, LocalDateTime eventDate, double ticketPrice, Venue venue) {
        this.title = title;
        this.description = description;
        this.eventDate = eventDate;
        setTicketPrice(ticketPrice);
        this.venue = venue;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public LocalDateTime getEventDate() {
        return eventDate;
    }

    public void setEventDate(LocalDateTime eventDate) {
        if (slot != null) {
            throw new IllegalStateException("Change the venue slot to reschedule the event.");
        }
        this.eventDate = eventDate;
    }

    public double getTicketPrice() {
        return ticketPrice;
    }

    public void setTicketPrice(double ticketPrice) {
        validatePrice(ticketPrice, slot);
        this.ticketPrice = ticketPrice;
    }

    public Venue getVenue() {
        return venue;
    }

    public void setVenue(Venue venue) {
        if (slot != null) {
            throw new IllegalStateException("Change the venue slot to move the event.");
        }
        this.venue = venue;
    }

    @Override
    public String toString() {
        return "SportEvent{" + "title=" + getTitle() + ", " + "description=" + getDescription() + ", " + "eventDate=" + getEventDate() + ", " + "ticketPrice=" + getTicketPrice() + "}";
    }
}
