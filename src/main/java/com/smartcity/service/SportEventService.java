package com.smartcity.service;

import com.smartcity.dto.SportEventDto;
import com.smartcity.entity.SportEvent;
import com.smartcity.entity.Venue;
import com.smartcity.entity.VenueSlot;
import com.smartcity.exception.NotFoundException;
import com.smartcity.repository.SportEventRepository;
import com.smartcity.repository.VenueRepository;
import com.smartcity.repository.VenueSlotRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class SportEventService {

    private final SportEventRepository repository;
    private final VenueRepository venueRepository;

    private final VenueSlotRepository slots;

    public SportEventService(SportEventRepository repository, VenueRepository venueRepository, VenueSlotRepository slots) {
        this.repository = repository;
        this.venueRepository = venueRepository;
        this.slots = slots;
    }

    @Transactional(readOnly = true)
    public List<SportEventDto> findAll() {
        return repository.findAll().stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public SportEventDto findById(Long id) {
        return toDto(load(id));
    }

    public SportEventDto create(SportEventDto dto) {
        SportEvent e = new SportEvent(dto.title(), dto.description(), null, dto.ticketPrice(), null);
        apply(e, dto);
        return toDto(repository.save(e));
    }

    public SportEventDto update(Long id, SportEventDto dto) {
        SportEvent e = lock(id);
        apply(e, dto);
        return toDto(repository.save(e));
    }

    public void delete(Long id) {
        repository.delete(lock(id));
    }

    private SportEvent load(Long id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("SportEvent " + id + " not found"));
    }

    private SportEvent lock(Long id) {
        return repository.lockById(id).orElseThrow(() -> new NotFoundException("Sport event not found."));
    }

    private void apply(SportEvent event, SportEventDto dto) {
        VenueSlot slot = dto.slotId() == null ? event.getSlot() : slots.lockById(dto.slotId())
                .orElseThrow(() -> new NotFoundException("Venue slot not found."));
        if (slot == null && (dto.eventDate() == null || dto.venueId() == null)) {
            throw new IllegalArgumentException("Choose a venue slot or provide a venue and event date.");
        }
        Venue venue = slot == null ? venueRepository.findById(dto.venueId())
                .orElseThrow(() -> new NotFoundException("Venue not found.")) : slot.getVenue();
        int capacity = dto.ticketCapacity() == null ? event.getTicketCapacity() : dto.ticketCapacity();
        event.schedule(slot, venue, dto.eventDate(), dto.ticketPrice(), capacity);
        event.setTitle(dto.title());
        event.setDescription(dto.description());
    }

    private SportEventDto toDto(SportEvent event) {
        return new SportEventDto(event.getId(), event.getTitle(), event.getDescription(), event.getEventDate(),
                event.getTicketPrice(), event.getVenue().getId(),
                event.getSlot() == null ? null : event.getSlot().getId(),
                event.getTicketCapacity(), event.availableTickets());
    }
}
