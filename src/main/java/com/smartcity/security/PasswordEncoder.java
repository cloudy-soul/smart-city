package com.smartcity.security;

import java.util.Base64;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class PasswordEncoder {
    private static final int SALT_BYTES = 16;
    private static final int HASH_BYTES = 32;
    private static final String PREFIX = "{pbkdf2}";
    private final Pbkdf2PasswordEncoder delegate;

    public PasswordEncoder() {
        delegate = new Pbkdf2PasswordEncoder("", SALT_BYTES, 600_000,
                Pbkdf2PasswordEncoder.SecretKeyFactoryAlgorithm.PBKDF2WithHmacSHA256);
        delegate.setEncodeHashAsBase64(true);
    }

    public String encode(String password) {
        return PREFIX + delegate.encode(password);
    }

    public boolean matches(String password, String hash) {
        try {
            if (hash.startsWith(PREFIX)) return delegate.matches(password, hash.substring(PREFIX.length()));
            // Older accounts store the same PBKDF2 salt and hash as two Base64 fields.
            var fields = hash.split("\\$", -1);
            if (fields.length != 2) return false;
            byte[] salt = Base64.getDecoder().decode(fields[0]);
            byte[] digest = Base64.getDecoder().decode(fields[1]);
            if (salt.length != SALT_BYTES || digest.length != HASH_BYTES) return false;
            byte[] combined = new byte[SALT_BYTES + HASH_BYTES];
            System.arraycopy(salt, 0, combined, 0, SALT_BYTES);
            System.arraycopy(digest, 0, combined, SALT_BYTES, HASH_BYTES);
            return delegate.matches(password, Base64.getEncoder().encodeToString(combined));
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
