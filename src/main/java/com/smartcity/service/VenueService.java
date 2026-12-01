package com.smartcity.service;

import com.smartcity.dto.VenueDto;
import com.smartcity.entity.City;
import com.smartcity.entity.Venue;
import com.smartcity.exception.NotFoundException;
import com.smartcity.factory.PlaceFactory;
import com.smartcity.repository.CityRepository;
import com.smartcity.repository.VenueRepository;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class VenueService {

    private final PlaceFactory placeFactory = new PlaceFactory();
    private final VenueRepository repository;
    private final CityRepository cityRepository;

    public VenueService(VenueRepository repository, CityRepository cityRepository) {
        this.repository = repository;
        this.cityRepository = cityRepository;
    }

    @Transactional(readOnly = true)
    public List<VenueDto> findAll() {
        return repository.findAll().stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public VenueDto findById(Long id) {
        return toDto(load(id));
    }

    public VenueDto create(VenueDto dto) {
        Venue e = toEntity(dto);
        return toDto(repository.save(e));
    }

    public VenueDto update(Long id, VenueDto dto) {
        Venue e = load(id);
        apply(e, dto);
        return toDto(repository.save(e));
    }

    public void delete(Long id) {
        repository.delete(load(id));
    }

    private Venue load(Long id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("Venue " + id + " not found"));
    }

    private City findCity(Long id) {
        return cityRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("City " + id + " does not exist"));
    }

    private Venue toEntity(VenueDto dto) {
        Venue e = (Venue) placeFactory.createPlace("venue");
        apply(e, dto);
        return e;
    }

    private void apply(Venue e, VenueDto dto) {
        e.setName(dto.name());
        e.setDescription(dto.description());
        e.setLatitude(dto.latitude());
        e.setLongitude(dto.longitude());
        e.setAddress(dto.address());
        e.setCity(dto.cityId() == null ? null : findCity(dto.cityId()));
        e.setVenueType(dto.venueType());
        e.setCapacity(dto.capacity());
    }

    private VenueDto toDto(Venue e) {
        return new VenueDto(e.getId(),
                e.getName(),
                e.getDescription(),
                e.getLatitude(),
                e.getLongitude(),
                e.getAddress(),
                e.getCity() == null ? null : e.getCity().getId(),
                e.getVenueType(),
                e.getCapacity());
    }
}
