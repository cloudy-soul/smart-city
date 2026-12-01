package com.smartcity.search;

import com.smartcity.entity.BaseEntity;
import com.smartcity.entity.EducationalInstitution;
import com.smartcity.entity.TourismPlace;
import com.smartcity.entity.Venue;
import com.smartcity.repository.PlaceRepository;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class PlaceSearchStrategy implements SearchStrategy {
    private final PlaceRepository places;

    public PlaceSearchStrategy(PlaceRepository places) {
        this.places = places;
    }

    @Override
    public List<BaseEntity> search(String query) {
        return places.findAll().stream().filter(place -> SearchService.matches(query,
                place.getName(), place.getDescription(), place.getAddress(), place.getCity().getName(),
                place instanceof TourismPlace tourism ? tourism.getCategory()
                        : place instanceof EducationalInstitution school ? school.getInstitutionType()
                        : place instanceof Venue venue ? venue.getVenueType() : null))
                .map(BaseEntity.class::cast).toList();
    }
}
