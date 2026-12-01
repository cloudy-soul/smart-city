package com.smartcity.search;

import static org.junit.jupiter.api.Assertions.*;

import com.smartcity.entity.BaseEntity;
import com.smartcity.entity.City;
import java.util.List;
import org.junit.jupiter.api.Test;

class SearchStrategyTest {

    private static final City RESULT = new City("Casablanca", "Morocco", "Example", 0, 0);

    private static SearchStrategy sample() {
        return new SearchStrategy() {
            @Override
            public List<BaseEntity> search(String query) {
                return List.of(RESULT);
            }
        };
    }

    @Test
    void canCreateConcreteImplementation() {
        SearchStrategy strategy = sample();

        assertNotNull(strategy);
    }

    @Test
    void searchReturnsExpectedResults() {
        SearchStrategy strategy = sample();

        assertEquals(
            List.of(RESULT),
            strategy.search("example")
        );
    }
}
