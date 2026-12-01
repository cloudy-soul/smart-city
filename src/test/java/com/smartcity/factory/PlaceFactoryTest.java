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
        var error = assertThrows(IllegalArgumentException.class, () -> factory.createPlace("unknown"));
        assertEquals("Unknown place type: unknown. Supported types are tourism, education, and venue.", error.getMessage());
        assertThrows(IllegalArgumentException.class, () -> factory.createPlace(null));
    }
}
