package com.smartcity.service;

import com.smartcity.dto.EducationalInstitutionDto;
import com.smartcity.entity.City;
import com.smartcity.entity.EducationalInstitution;
import com.smartcity.exception.NotFoundException;
import com.smartcity.factory.PlaceFactory;
import com.smartcity.repository.CityRepository;
import com.smartcity.repository.EducationalInstitutionRepository;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class EducationalInstitutionService {

    private final PlaceFactory placeFactory = new PlaceFactory();
    private final EducationalInstitutionRepository repository;
    private final CityRepository cityRepository;

    public EducationalInstitutionService(EducationalInstitutionRepository repository, CityRepository cityRepository) {
        this.repository = repository;
        this.cityRepository = cityRepository;
    }

    @Transactional(readOnly = true)
    public List<EducationalInstitutionDto> findAll() {
        return repository.findAll().stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public EducationalInstitutionDto findById(Long id) {
        return toDto(load(id));
    }

    public EducationalInstitutionDto create(EducationalInstitutionDto dto) {
        EducationalInstitution e = toEntity(dto);
        return toDto(repository.save(e));
    }

    public EducationalInstitutionDto update(Long id, EducationalInstitutionDto dto) {
        EducationalInstitution e = load(id);
        apply(e, dto);
        return toDto(repository.save(e));
    }

    public void delete(Long id) {
        repository.delete(load(id));
    }

    private EducationalInstitution load(Long id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("EducationalInstitution " + id + " not found"));
    }

    private City findCity(Long id) {
        return cityRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("City " + id + " does not exist"));
    }

    private EducationalInstitution toEntity(EducationalInstitutionDto dto) {
        EducationalInstitution e = (EducationalInstitution) placeFactory.createPlace("education");
        apply(e, dto);
        return e;
    }

    private void apply(EducationalInstitution e, EducationalInstitutionDto dto) {
        e.setName(dto.name());
        e.setDescription(dto.description());
        e.setLatitude(dto.latitude());
        e.setLongitude(dto.longitude());
        e.setAddress(dto.address());
        e.setCity(dto.cityId() == null ? null : findCity(dto.cityId()));
        e.setInstitutionType(dto.institutionType());
        e.setWebsite(dto.website());
        e.setContactEmail(dto.contactEmail());
    }

    private EducationalInstitutionDto toDto(EducationalInstitution e) {
        return new EducationalInstitutionDto(e.getId(),
                e.getName(),
                e.getDescription(),
                e.getLatitude(),
                e.getLongitude(),
                e.getAddress(),
                e.getCity() == null ? null : e.getCity().getId(),
                e.getInstitutionType(),
                e.getWebsite(),
                e.getContactEmail());
    }
}
