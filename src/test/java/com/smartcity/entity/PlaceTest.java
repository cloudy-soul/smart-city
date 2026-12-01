package com.smartcity.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import com.smartcity.util.Coordinates;
import java.util.List;
import org.junit.jupiter.api.Test;

class PlaceTest {

    private static Place sample() {
    return new Place(
        "sample",
        "sample",
        1.0,
        1.0,
        "sample",
        new City("sample", "sample", "sample", 1.0, 1.0)
    ) {};
}

    @Test
    void constructsValidInstance() {
        Place o = sample();
        assertNotNull(o);
        assertTrue((Object) o instanceof BaseEntity);
    }

    @Test
    void nameIsStoredByConstructor() {
        Place o = sample();
        assertEquals("sample", o.getName());
    }

    @Test
    void descriptionIsStoredByConstructor() {
        Place o = sample();
        assertEquals("sample", o.getDescription());
    }

    @Test
    void latitudeIsStoredByConstructor() {
        Place o = sample();
        assertEquals(1.0, o.getLatitude(), 1e-9);
    }

    @Test
    void longitudeIsStoredByConstructor() {
        Place o = sample();
        assertEquals(1.0, o.getLongitude(), 1e-9);
    }

    @Test
    void addressIsStoredByConstructor() {
        Place o = sample();
        assertEquals("sample", o.getAddress());
    }

    @Test
    void setNameUpdatesValue() {
        Place o = sample();
        o.setName("other");
        assertEquals("other", o.getName());
    }

    @Test
    void setDescriptionUpdatesValue() {
        Place o = sample();
        o.setDescription("other");
        assertEquals("other", o.getDescription());
    }

    @Test
    void setLatitudeUpdatesValue() {
        Place o = sample();
        o.setLatitude(2.0);
        assertEquals(2.0, o.getLatitude(), 1e-9);
    }

    @Test
    void setLongitudeUpdatesValue() {
        Place o = sample();
        o.setLongitude(2.0);
        assertEquals(2.0, o.getLongitude(), 1e-9);
    }

    @Test
    void setAddressUpdatesValue() {
        Place o = sample();
        o.setAddress("other");
        assertEquals("other", o.getAddress());
    }

    @Test
    void nameRejects_not_blank() {
        Place o = sample();
        o.setName("");
        Validator v = Validation.buildDefaultValidatorFactory().getValidator();
        assertFalse(v.validate(o).isEmpty());
    }

    private static List<Place> concretePlaces() {
        City city = new City("Casablanca", "Morocco", "", 0, 0);
        return List.of(
                new TourismPlace("Museum", "", 33, -7, "", city, "Culture", "", 0),
                new EducationalInstitution("Library", "", -15, 25, "", city, "Library", "", "library@example.com"),
                new Venue("Court", "", 0, 0, "", city, "Court", 100));
    }

    @Test
    void languageLookupFallsBackToStoredNameAcrossSubclasses() {
        for (Place place : concretePlaces()) {
            assertEquals(place.getName(), place.getName("fr"));
            assertEquals(place.getName(), place.getName(null));
        }
    }

    @Test
    void coordinatesPreserveLatitudeAndLongitudeAcrossSubclasses() {
        assertEquals(List.of(new Coordinates(33, -7), new Coordinates(-15, 25), new Coordinates(0, 0)),
                concretePlaces().stream().map(Place::getCoordinates).toList());
    }

    @Test
    void updateDetailsRejectsInvalidStateBeforeChangingPlace() {
        Place place = concretePlaces().get(0);
        assertThrows(IllegalArgumentException.class, () -> place.updateDetails("New name", "New description",
                new Coordinates(1, 2), "New address", null));
        assertEquals("Museum", place.getName());
        assertEquals(new Coordinates(33, -7), place.getCoordinates());
    }
}
