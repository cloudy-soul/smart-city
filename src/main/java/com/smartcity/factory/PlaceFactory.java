package com.smartcity.factory;

import com.smartcity.entity.EducationalInstitution;
import com.smartcity.entity.Place;
import com.smartcity.entity.TourismPlace;
import com.smartcity.entity.Venue;
import java.util.Locale;

public class PlaceFactory {

    public Place createPlace(String type) {
        return switch (type == null ? "" : type.strip().toLowerCase(Locale.ROOT)) {
            case "tourism", "tourismplace", "tourism_place" -> new TourismPlace(null, null, 0, 0, null, null, null, null, 0);
            case "education", "educationalinstitution", "educational_institution" ->
                    new EducationalInstitution(null, null, 0, 0, null, null, null, null, null);
            case "venue" -> new Venue(null, null, 0, 0, null, null, null, 0);
            default -> throw new IllegalArgumentException("Unknown place type: " + type);
        };
    }
}
