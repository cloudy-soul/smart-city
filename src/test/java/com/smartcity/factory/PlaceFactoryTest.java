package com.smartcity.factory;

import static org.junit.jupiter.api.Assertions.*;

import com.smartcity.entity.EducationalInstitution;
import com.smartcity.entity.TourismPlace;
import com.smartcity.entity.Venue;
import org.junit.jupiter.api.Test;

class PlaceFactoryTest {

    private static PlaceFactory sample() {
        return new PlaceFactory();
    }

    @Test
    void constructsValidInstance() {
        PlaceFactory o = sample();
        assertNotNull(o);
    }

    @Test
    void createsSupportedPlaceTypesAndRejectsUnknownType() {
        var factory = sample();
        assertInstanceOf(TourismPlace.class, factory.createPlace("TourismPlace"));
        assertInstanceOf(EducationalInstitution.class, factory.createPlace("education"));
        assertInstanceOf(Venue.class, factory.createPlace("venue"));
        assertThrows(IllegalArgumentException.class, () -> factory.createPlace("unknown"));
    }
}
