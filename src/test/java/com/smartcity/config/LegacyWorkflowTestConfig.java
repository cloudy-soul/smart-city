package com.smartcity.config;

import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcBuilderCustomizer;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** Existing workflow tests operate directly on fixture data. Separate tests exercise the real chain. */
@TestConfiguration
public class LegacyWorkflowTestConfig {
    private static final String HEADER = "X-Atlas-Test-Workflow";

    @Bean
    @Order(0)
    SecurityFilterChain legacyTestChain(HttpSecurity http, HttpSessionSecurityContextRepository contexts) throws Exception {
        return http.securityMatcher(request -> "fixture".equals(request.getHeader(HEADER)))
                .securityContext(context -> context.securityContextRepository(contexts))
                .csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(requests -> requests.anyRequest().permitAll())
                .build();
    }

    @Bean
    MockMvcBuilderCustomizer fixtureHeader() {
        return builder -> builder.defaultRequest(get("/").header(HEADER, "fixture"));
    }
}
