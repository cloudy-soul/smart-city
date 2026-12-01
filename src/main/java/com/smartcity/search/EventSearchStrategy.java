package com.smartcity.search;

import com.smartcity.entity.BaseEntity;
import com.smartcity.repository.SportEventRepository;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class EventSearchStrategy implements SearchStrategy {
    private final SportEventRepository events;

    public EventSearchStrategy(SportEventRepository events) {
        this.events = events;
    }

    @Override
    public List<BaseEntity> search(String query) {
        return events.findAll().stream().filter(event -> SearchService.matches(query, event.getTitle(), event.getDescription(),
                event.getVenue().getName(), event.getVenue().getAddress(), event.getVenue().getCity().getName(), "Sport event"))
                .map(BaseEntity.class::cast).toList();
    }
}
