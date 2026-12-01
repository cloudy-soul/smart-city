package com.smartcity.service;

import com.smartcity.dto.TourismPlaceDto;
import com.smartcity.entity.City;
import com.smartcity.entity.TourismPlace;
import com.smartcity.exception.NotFoundException;
import com.smartcity.factory.PlaceFactory;
import com.smartcity.repository.CityRepository;
import com.smartcity.repository.TourismPlaceRepository;
import com.smartcity.util.Coordinates;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class TourismPlaceService {

    private final PlaceFactory placeFactory;
    private final TourismPlaceRepository repository;
    private final CityRepository cityRepository;

    public TourismPlaceService(TourismPlaceRepository repository, CityRepository cityRepository, PlaceFactory placeFactory) {
        this.placeFactory = placeFactory;
        this.repository = repository;
        this.cityRepository = cityRepository;
    }

    @Transactional(readOnly = true)
    public List<TourismPlaceDto> findAll() {
        return repository.findAll().stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public TourismPlaceDto findById(Long id) {
        return toDto(load(id));
    }

    public TourismPlaceDto create(TourismPlaceDto dto) {
        TourismPlace e = toEntity(dto);
        return toDto(repository.save(e));
    }

    public TourismPlaceDto update(Long id, TourismPlaceDto dto) {
        TourismPlace e = load(id);
        apply(e, dto);
        return toDto(repository.save(e));
    }

    public void delete(Long id) {
        repository.delete(load(id));
    }

    private TourismPlace load(Long id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("TourismPlace " + id + " not found"));
    }

    private City findCity(Long id) {
        return cityRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("City " + id + " does not exist"));
    }

    private TourismPlace toEntity(TourismPlaceDto dto) {
        TourismPlace e = (TourismPlace) placeFactory.createPlace(PlaceFactory.TOURISM);
        apply(e, dto);
        return e;
    }

    private void apply(TourismPlace e, TourismPlaceDto dto) {
        e.updateDetails(dto.name(), dto.description(), new Coordinates(dto.latitude(), dto.longitude()),
                dto.address(), findCity(dto.cityId()));
        e.setCategory(dto.category());
        e.setOpeningHours(dto.openingHours());
        e.setRating(dto.rating());
    }

    private TourismPlaceDto toDto(TourismPlace e) {
        return new TourismPlaceDto(e.getId(),
                e.getName(),
                e.getDescription(),
                e.getLatitude(),
                e.getLongitude(),
                e.getAddress(),
                e.getCity() == null ? null : e.getCity().getId(),
                e.getCategory(),
                e.getOpeningHours(),
                e.getRating());
    }
}
