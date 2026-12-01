package com.smartcity.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

public class RateLimitFilter extends OncePerRequestFilter {
    private static final int MAX_BUCKETS = 10_000;

    private record Key(String action, String address) {}
    private record Bucket(long expiresAt, int count) {}

    private final long windowMillis;
    private final int signin;
    private final int register;
    private final int reset;
    private final int sensitive;
    private final Map<Key, Bucket> buckets = new HashMap<>();

    public RateLimitFilter(Duration window, int signin, int register, int reset, int sensitive) {
        windowMillis = window.toMillis();
        if (windowMillis < 1000 || signin < 1 || register < 1 || reset < 1 || sensitive < 1) {
            throw new IllegalArgumentException("Rate limits must be positive and the window must be at least one second.");
        }
        this.signin = signin;
        this.register = register;
        this.reset = reset;
        this.sensitive = sensitive;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        String path = UrlPathHelper.defaultInstance.getPathWithinApplication(request);
        if (path.matches("/api/cvs/mine/[0-9]+")) path = "/api/cvs/mine/{id}";
        String route = request.getMethod() + " " + path;
        int limit = switch (route) {
            case "POST /api/account/signin" -> signin;
            case "POST /api/account/register" -> register;
            case "POST /api/account/password-reset" -> reset;
            case "POST /api/account/password-reset/confirm", "PUT /api/account/password",
                    "POST /api/cvs/upload", "PUT /api/cvs/mine/{id}", "POST /api/atlas-visits" -> sensitive;
            default -> 0;
        };
        long wait = limit == 0 ? 0 : retryAfter(new Key(route, request.getRemoteAddr()), limit, System.currentTimeMillis());
        if (wait == 0) {
            chain.doFilter(request, response);
        } else {
            response.setHeader("Retry-After", Long.toString(wait));
            response.setStatus(429);
            response.setContentType("application/problem+json");
            response.getWriter().write("{\"status\":429,\"detail\":\"Too many requests. Try again later.\"}");
        }
    }

    private synchronized long retryAfter(Key key, int limit, long now) {
        Bucket bucket = buckets.get(key);
        if (bucket == null || now >= bucket.expiresAt()) {
            if (buckets.size() >= MAX_BUCKETS) {
                buckets.values().removeIf(item -> item.expiresAt() <= now);
                if (buckets.size() >= MAX_BUCKETS) return (windowMillis + 999) / 1000;
            }
            buckets.put(key, new Bucket(now + windowMillis, 1));
        } else if (bucket.count() >= limit) {
            return (bucket.expiresAt() - now + 999) / 1000;
        } else {
            buckets.put(key, new Bucket(bucket.expiresAt(), bucket.count() + 1));
        }
        return 0;
    }
}
