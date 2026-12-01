package com.smartcity.controller;

import com.smartcity.search.SearchService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SearchController {
    private final SearchService search;

    public SearchController(SearchService search) {
        this.search = search;
    }

    @GetMapping("/api/search")
    public List<SearchService.Match> search(@Valid @ModelAttribute SearchService.Filters filters) {
        return search.search(filters);
    }
}
