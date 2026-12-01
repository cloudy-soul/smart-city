package com.smartcity.security;

import static org.junit.jupiter.api.Assertions.*;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class RateLimitFilterTest {
    @Test
    void rejectsInvalidRateLimitConfiguration() {
        assertThrows(IllegalArgumentException.class, () -> new RateLimitFilter(Duration.ZERO, 1, 1, 1, 1));
    }
}
