package com.smartcity.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class TokenTest {

    private static Token sample() {
        return new Token(null, null, "sample");
    }

    @Test
    void constructsValidInstance() {
        Token o = sample();
        assertNotNull(o);
    }

    @Test
    void tokenValueIsStoredByConstructor() {
        Token o = sample();
        assertEquals("sample", o.getTokenValue());
    }

    @Test
    void setTokenValueUpdatesValue() {
        Token o = sample();
        o.setTokenValue("other");
        assertEquals("other", o.getTokenValue());
    }

    @Test
    void expiryIsInclusiveAndRequiresAnExpirationDate() {
        Token token = sample();
        assertTrue(token.isExpired());
        token.setExpirationDateTime(Instant.now());
        assertTrue(token.isExpired());
        token.setExpirationDateTime(Instant.now().plusSeconds(60));
        assertFalse(token.isExpired());
    }
}
