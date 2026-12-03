package com.smartcity.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.URI;
import org.junit.jupiter.api.Test;

class SmtpResetMailConfigTest {
    @Test
    void acceptsLocalHttpOnlyOutsideProduction() {
        String local = "http://localhost:8080";
        assertEquals(URI.create(local), SmtpResetMailConfig.validateOrigin(local, false));
        assertThrows(IllegalStateException.class, () -> SmtpResetMailConfig.validateOrigin(local, true));
        assertThrows(IllegalStateException.class,
                () -> SmtpResetMailConfig.validateOrigin("http://localhost.example.test", false));
        String secure = "https://atlas.example.test";
        assertEquals(URI.create(secure), SmtpResetMailConfig.validateOrigin(secure, true));
    }
}
