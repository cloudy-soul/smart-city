package com.smartcity.config;

import com.smartcity.repository.UsersRepository;
import com.smartcity.security.AccountSessionFilter;
import com.smartcity.security.RateLimitFilter;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Arrays;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import com.smartcity.security.TabSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;

@Configuration
public class AtlasAccessConfig {
    private static final String[] CATALOGUE = Stream.of("cities", "tourism_places", "educational_institutions",
            "venues", "venue_slots", "sport_events", "jobs", "companies", "places")
            .flatMap(resource -> Stream.of("/api/" + resource, "/api/" + resource + "/{id}"))
            .toArray(String[]::new);
    private static final String[] STATIC = {"/", "/index.html", "/city.html", "/tourism.html", "/education.html",
            "/sports.html", "/jobs.html", "/business.html", "/search.html", "/account.html", "/admin.html",
            "/privacy.html", "/terms.html", "/atlas.css", "/app.js", "/pagination.js", "/catalog-api.js",
            "/atlas-analytics.js", "/admin-data.js", "/cookie-banner.js", "/live-places.js",
            "/artwork.js", "/data.js", "/ui.js", "/assets/borders.js", "/assets/cities.js",
            "/assets/casablanca-boundary.js", "/assets/vector-tile/decoder.js", "/assets/leaflet/leaflet.js",
            "/assets/leaflet/leaflet.css"};

    @Bean
    TabSecurityContextRepository securityContextRepository() {
        return new TabSecurityContextRepository();
    }

    @Bean
    SecurityFilterChain atlasSecurity(HttpSecurity http, UsersRepository users,
                                      TabSecurityContextRepository contexts,
                                      @Value("${app.security.rate-limit.window:1m}") Duration window,
                                      @Value("${app.security.rate-limit.signin:12}") int signin,
                                      @Value("${app.security.rate-limit.register:6}") int register,
                                      @Value("${app.security.rate-limit.reset:6}") int reset,
                                      @Value("${app.security.rate-limit.sensitive:60}") int sensitive)
            throws Exception {
        http.securityContext(context -> context.securityContextRepository(contexts))
                .requestCache(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((req, res, ex) -> problem(res, 401, "Sign in to continue."))
                        .accessDeniedHandler((req, res, ex) -> problem(res, 403, "Access denied or invalid CSRF token.")))
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives(
                                "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; "
                                + "img-src 'self' data: https://tile.openstreetmap.org; "
                                + "connect-src 'self' https://tiles.openfreemap.org; "
                                + "object-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'"))
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN)))
                .addFilterAfter(new AccountSessionFilter(users, contexts), SecurityContextHolderFilter.class)
                .addFilterBefore(new RateLimitFilter(window, signin, register, reset, sensitive), AuthorizationFilter.class)
                .authorizeHttpRequests(auth -> {
                    auth.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll();
                    auth.requestMatchers("/api/jobs/manage").hasAnyRole("EMPLOYER", "SUPER_ADMIN");
                    for (var method : Arrays.asList(HttpMethod.GET, HttpMethod.HEAD)) {
                        auth.requestMatchers(method, STATIC).permitAll()
                                .requestMatchers(method, CATALOGUE).permitAll()
                                .requestMatchers(method, "/api/search", "/api/business_news",
                                        "/api/atlas-visits/collection", "/api/account/csrf").permitAll();
                    }
                    auth.requestMatchers(HttpMethod.POST, "/api/account/signin", "/api/account/register",
                                    "/api/account/password-reset", "/api/account/password-reset/confirm", "/api/atlas-visits").permitAll()
                            .requestMatchers("/api/account/bootstrap-admin", "/api/tokens/**", "/api/online_sessions/**").denyAll()
                            .requestMatchers("/api/account", "/api/account/password", "/api/account/signout",
                                    "/api/favourites/**", "/api/cvs/mine/**", "/api/cvs/upload", "/api/cvs/{id}/file",
                                    "/api/bookings/mine", "/api/bookings/reservations", "/api/bookings/{id}/cancel",
                                    "/api/job_applications/mine", "/api/job_applications/submissions").authenticated()
                            .requestMatchers(HttpMethod.POST, "/api/jobs").hasAnyRole("ADMIN", "EMPLOYER")
                            .requestMatchers(HttpMethod.PUT, "/api/jobs/{id}").hasAnyRole("EMPLOYER", "SUPER_ADMIN")
                            .requestMatchers(HttpMethod.PATCH, "/api/jobs/{id}/close").hasAnyRole("EMPLOYER", "SUPER_ADMIN")
                            .requestMatchers(HttpMethod.DELETE, "/api/jobs/{id}").hasAnyRole("EMPLOYER", "SUPER_ADMIN")
                            .requestMatchers("/api/job_applications/**", "/api/cvs/{id}/review").hasAnyRole("EMPLOYER", "SUPER_ADMIN")
                            .requestMatchers("/api/**").hasRole("ADMIN")
                            .anyRequest().denyAll();
                });
        return http.build();
    }

    private static void problem(HttpServletResponse response, int status, String detail) throws IOException {
        response.setStatus(status);
        response.setContentType("application/problem+json");
        response.getWriter().write("{\"status\":" + status + ",\"detail\":\"" + detail + "\"}");
    }
}
