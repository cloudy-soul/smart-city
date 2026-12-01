package com.smartcity.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartcity.entity.City;
import com.smartcity.entity.TourismPlace;
import com.smartcity.repository.PlaceRepository;
import java.util.List;
import org.junit.jupiter.api.Test;

class PlaceSearchStrategyTest {

    @Test
    void matchesAcrossFieldsIgnoringAccentsAndCase() {
        var city = new City("Casablanca", "Morocco", "", 0, 0);
        var match = new TourismPlace("Café promenade", "", 0, 0, "Waterfront", city, "Outdoors", "", 0);
        var other = new TourismPlace("Museum", "", 0, 0, "Waterfront", city, "Culture", "", 0);
        var places = mock(PlaceRepository.class);
        when(places.findAll()).thenReturn(List.of(match, other));

        assertEquals(List.of(match), new PlaceSearchStrategy(places).search("CAFE waterfront"));
    }
}
