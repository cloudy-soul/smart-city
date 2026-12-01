package com.smartcity.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartcity.entity.City;
import com.smartcity.entity.SportEvent;
import com.smartcity.entity.Venue;
import com.smartcity.repository.SportEventRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class EventSearchStrategyTest {

    @Test
    void matchesEventTitleAndVenueAddress() {
        var city = new City("Casablanca", "Morocco", "", 0, 0);
        var venue = new Venue("Community court", "", 0, 0, "Maarif", city, "Court", 100);
        var date = LocalDateTime.of(2099, 1, 1, 10, 0);
        var match = new SportEvent("Basketball final", "", date, 10, venue);
        var other = new SportEvent("Volleyball final", "", date, 10, venue);
        var events = mock(SportEventRepository.class);
        when(events.findAll()).thenReturn(List.of(match, other));

        assertEquals(List.of(match), new EventSearchStrategy(events).search("maarif basketball"));
    }
}
