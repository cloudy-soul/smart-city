package com.smartcity.search;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.smartcity.repository.BusinessNewsRepository;
import com.smartcity.repository.CompanyRepository;
import com.smartcity.repository.JobRepository;

import java.util.List;
import org.junit.jupiter.api.Test;

class SearchServiceTest {

    private static SearchService sample() {
        SearchStrategy strategy = new SearchStrategy() {
            @Override
            public List<com.smartcity.entity.BaseEntity> search(String query) {
                return List.of();
            }
        };

        return new SearchService(strategy);
    }

    @Test
    void constructsValidInstance() {
        SearchService service = sample();
        assertNotNull(service);
    }
    @Test
    void sportsModuleSelectsEventStrategyWithoutScanningPlaces() {
        var places = mock(PlaceSearchStrategy.class);
        var events = mock(EventSearchStrategy.class);
        var service = new SearchService(places, events, mock(CompanyRepository.class),
                mock(JobRepository.class), mock(BusinessNewsRepository.class));

        service.search(new SearchService.Filters("basketball", null, " SPORTS ", null, null, null, null));

        verify(events).search("basketball");
        verifyNoInteractions(places);
    }
}
