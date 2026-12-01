package com.smartcity.security;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class PasswordEncoderTest {

    private static PasswordEncoder sample() {
        return new PasswordEncoder();
    }

    @Test
    void constructsValidInstance() {
        PasswordEncoder o = sample();
        assertNotNull(o);
    }

    @Test
    void encodingUsesAUniqueSalt() {
        var encoder = sample();
        String first = encoder.encode("example password");
        assertNotEquals("example password", first);
        assertNotEquals(first, encoder.encode("example password"));
    }

    @Test
    void matchesTheStoredFormatAndRejectsOtherPasswords() {
        var encoder = sample();
        String hash = encoder.encode("example password");
        assertTrue(encoder.matches("example password", hash));
        assertFalse(encoder.matches("other password", hash));
        assertFalse(encoder.matches("example password", "invalid hash"));
    }
    @Test
    void legacySaltAndHashRemainCompatible() throws Exception {
        byte[] salt = new byte[16];
        var spec = new javax.crypto.spec.PBEKeySpec("legacy account passphrase".toCharArray(), salt, 600_000, 256);
        byte[] hash = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        var base64 = java.util.Base64.getEncoder();
        assertTrue(sample().matches("legacy account passphrase",
                base64.encodeToString(salt) + "$" + base64.encodeToString(hash)));
    }
}
