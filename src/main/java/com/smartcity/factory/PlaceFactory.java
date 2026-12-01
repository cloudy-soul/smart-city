package com.smartcity.factory;

import com.smartcity.entity.EducationalInstitution;
import com.smartcity.entity.Place;
import com.smartcity.entity.TourismPlace;
import com.smartcity.entity.Venue;
import java.util.Locale;
import org.springframework.stereotype.Component;

@Component
public class PlaceFactory {

    public static final String TOURISM = "tourism";
    public static final String EDUCATION = "education";
    public static final String VENUE = "venue";

    public Place createPlace(String type) {
        return switch (type == null ? "" : type.strip().toLowerCase(Locale.ROOT)) {
            case TOURISM, "tourismplace", "tourism_place" -> new TourismPlace(null, null, 0, 0, null, null, null, null, 0);
            case EDUCATION, "educationalinstitution", "educational_institution" ->
                    new EducationalInstitution(null, null, 0, 0, null, null, null, null, null);
            case VENUE -> new Venue(null, null, 0, 0, null, null, null, 0);
            default -> throw new IllegalArgumentException("Unknown place type: " + type
                    + ". Supported types are tourism, education, and venue.");
        };
    }
}
