package com.smartcity.search;

import com.smartcity.entity.BaseEntity;
import com.smartcity.entity.EducationalInstitution;
import com.smartcity.entity.SportEvent;
import com.smartcity.entity.TourismPlace;
import com.smartcity.entity.Venue;
import com.smartcity.repository.BusinessNewsRepository;
import com.smartcity.repository.CompanyRepository;
import com.smartcity.repository.JobRepository;
import java.text.Normalizer;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class SearchService {

    public record Match(String module, Long id) {}
    public record Filters(@Size(max = 255) String q, @Size(max = 255) String city,
                          @Size(max = 32) String module, @Size(max = 255) String category,
                          @Size(max = 255) String area, @Size(max = 32) String date,
                          @Size(max = 255) String employment) {}

    private record Entry(Match match, String city, String category, String area, String date, String employment) {}

    private volatile SearchStrategy strategy;
    private final Map<String, SearchStrategy> moduleStrategies;
    private CompanyRepository companies;
    private JobRepository jobs;
    private BusinessNewsRepository news;

    public SearchService(SearchStrategy strategy) {
        setStrategy(strategy);
        this.moduleStrategies = Map.of();
    }

    @Autowired
    public SearchService(PlaceSearchStrategy places, EventSearchStrategy events, CompanyRepository companies,
                         JobRepository jobs, BusinessNewsRepository news) {
        this.strategy = query -> {
            List<BaseEntity> results = new ArrayList<>(places.search(query));
            results.addAll(events.search(query));
            return results;
        };
        this.moduleStrategies = Map.of("tourism", places, "education", places, "venues", places, "sports", events);
        this.companies = companies;
        this.jobs = jobs;
        this.news = news;
    }

    public SearchStrategy getStrategy() {
        return strategy;
    }

    public void setStrategy(SearchStrategy strategy) {
        this.strategy = Objects.requireNonNull(strategy);
    }

    public List<BaseEntity> search(String query) {
        return strategy.search(query);
    }

    public List<Match> search(Filters filters) {
        String q = filters.q();
        List<Entry> results = new ArrayList<>();
        String module = filters.module() == null ? "" : normalize(filters.module().strip());
        SearchStrategy selected = moduleStrategies.get(module);
        List<BaseEntity> records = selected == null ? search(q) : selected.search(q);
        for (BaseEntity record : records) {
            if (record instanceof TourismPlace place) {
                results.add(new Entry(new Match("tourism", place.getId()), place.getCity().getName(),
                        place.getCategory(), place.getAddress(), null, null));
            } else if (record instanceof EducationalInstitution place) {
                results.add(new Entry(new Match("education", place.getId()), place.getCity().getName(),
                        place.getInstitutionType(), place.getAddress(), null, null));
            } else if (record instanceof Venue venue) {
                results.add(new Entry(new Match("venues", venue.getId()), venue.getCity().getName(),
                        venue.getVenueType(), venue.getAddress(), null, null));
            } else if (record instanceof SportEvent event) {
                results.add(new Entry(new Match("sports", event.getId()), event.getVenue().getCity().getName(),
                        "Sport event", event.getVenue().getAddress(), event.getEventDate().toLocalDate().toString(), null));
            }
        }
        for (var company : companies.findAll()) {
            if (matches(q, company.getName(), company.getTitle(), company.getDescription(), company.getAddress(), company.getCity())) {
                results.add(new Entry(new Match("business", company.getId()), company.getCity(),
                        company.getTitle(), company.getAddress(), null, null));
            }
        }
        for (var job : jobs.findAll()) {
            var company = job.getCompany();
            String city = company == null ? "Casablanca" : company.getCity();
            String area = company == null ? null : company.getAddress();
            if (matches(q, job.getTitle(), job.getDescription(), job.getIndustry(), job.getEmploymentType(),
                    job.getRequirements(), company == null ? null : company.getName(), city, area)) {
                results.add(new Entry(new Match("jobs", job.getId()), city, job.getIndustry(), area, null, job.getEmploymentType()));
            }
        }
        for (var item : news.findByPublishedAtIsNotNullOrderByPublishedAtDesc()) {
            var company = item.getCompany();
            if (matches(q, item.getTitle(), item.getBody(), item.getCategory().name(), company.getName(), company.getCity())) {
                results.add(new Entry(new Match("news", item.getId()), company.getCity(), item.getCategory().name(), null,
                        item.getPublishedAt().atOffset(java.time.ZoneOffset.UTC).toLocalDate().toString(), null));
            }
        }
        return results.stream().filter(row -> selected(citySlug(filters.city()), citySlug(row.city()))
                && (selected(filters.module(), row.match().module())
                    || ("business".equalsIgnoreCase(filters.module()) && "news".equals(row.match().module())))
                && selected(filters.category(), row.category()) && selected(filters.area(), row.area())
                && selected(filters.date(), row.date()) && selected(filters.employment(), row.employment()))
                .map(Entry::match).toList();
    }

    static boolean matches(String query, String... values) {
        if (query == null || query.isBlank()) return true;
        String text = normalize(Arrays.stream(values).filter(Objects::nonNull).collect(Collectors.joining(" ")));
        return Arrays.stream(normalize(query).strip().split("\\s+")).allMatch(text::contains);
    }

    private static String normalize(String text) {
        return Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    private static boolean selected(String filter, String value) {
        return filter == null || filter.isBlank() || filter.strip().equalsIgnoreCase("all")
                || (value != null && normalize(filter.strip()).equals(normalize(value.strip())));
    }

    private static String citySlug(String city) {
        return city == null ? null : normalize(city).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
    }
}
