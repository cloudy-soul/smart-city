package com.smartcity.service;

import jakarta.mail.MessagingException;
import java.net.URI;
import java.util.concurrent.Executor;
import org.slf4j.LoggerFactory;

public final class SendGridPasswordResetDelivery implements PasswordResetDelivery {
    private final PasswordResetMailer mailer;
    private final Executor executor;
    private final URI accountPage;

    public SendGridPasswordResetDelivery(PasswordResetMailer mailer, Executor executor, URI publicOrigin) {
        this.mailer = mailer;
        this.executor = executor;
        this.accountPage = publicOrigin.resolve("/account.html");
    }

    @Override
    public void deliver(String email, String token) {
        executor.execute(() -> send(email, accountPage + "?tab=reset#token=" + token));
    }

    private void send(String email, String resetLink) {
        try {
            mailer.send(email, resetLink);
        } catch (MessagingException | RuntimeException ex) {
            LoggerFactory.getLogger(SendGridPasswordResetDelivery.class).warn("Password reset email delivery failed.");
        }
    }
}
