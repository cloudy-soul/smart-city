package com.smartcity.service;

import com.smartcity.entity.Token;
import com.smartcity.repository.TokenRepository;
import com.smartcity.repository.UsersRepository;
import com.smartcity.security.PasswordEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * AuthService - generated from the UML diagram by diagram2app.
 */
@Service
public class AuthService {

    private static final Duration RESET_LIFETIME = Duration.ofMinutes(30);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UsersRepository users;
    private final TokenRepository tokens;
    private final PasswordEncoder passwords;
    private final Optional<PasswordResetDelivery> delivery;

    public AuthService(UsersRepository users, TokenRepository tokens, PasswordEncoder passwords,
                       Optional<PasswordResetDelivery> delivery) {
        this.users = users;
        this.tokens = tokens;
        this.passwords = passwords;
        this.delivery = delivery;
    }

    public void authenticate() {
        // TODO(diagram2app): the behaviour of AuthService.authenticate() is not specified in the diagram.
        throw new UnsupportedOperationException("AuthService.authenticate() is not implemented: behaviour not specified");
    }

    public void register() {
        // TODO(diagram2app): the behaviour of AuthService.register() is not specified in the diagram.
        throw new UnsupportedOperationException("AuthService.register() is not implemented: behaviour not specified");
    }

    @Transactional
    public void requestPasswordReset(String email) {
        if (delivery.isEmpty()) return;

        users.lockAccountByEmail(email.strip().toLowerCase(Locale.ROOT)).ifPresent(user -> {
            Instant now = Instant.now();
            byte[] bytes = new byte[32];
            RANDOM.nextBytes(bytes);
            String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            tokens.deleteByResetUserIdAndExpirationDateTimeLessThanEqual(user.getId(), now);
            tokens.save(Token.passwordReset(user, now, now.plus(RESET_LIFETIME), hash(rawToken)));
            String recipient = user.getAccount().getUsername();
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    try {
                        delivery.orElseThrow().deliver(recipient, rawToken);
                    } catch (RuntimeException ex) {
                        org.slf4j.LoggerFactory.getLogger(AuthService.class).warn("Password reset delivery failed.");
                    }
                }
            });
        });
    }

    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        Token token = tokens.findByTokenValueAndResetUserIdIsNotNull(hash(rawToken))
                .orElseThrow(AuthService::invalidReset);
        var user = users.lockById(token.getResetUserId()).orElseThrow(AuthService::invalidReset);
        if (token.isExpired() || !token.isCurrentFor(user)) {
            throw invalidReset();
        }
        user.getAccount().setPasswordHash(passwords.encode(newPassword));
        user.invalidateCredentials();
        tokens.deleteByResetUserId(user.getId());
    }

    private static IllegalArgumentException invalidReset() {
        return new IllegalArgumentException("This password reset code is invalid or has expired.");
    }

    private static String hash(String rawToken) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    public void logout() {
        // TODO(diagram2app): the behaviour of AuthService.logout() is not specified in the diagram.
        throw new UnsupportedOperationException("AuthService.logout() is not implemented: behaviour not specified");
    }
}
