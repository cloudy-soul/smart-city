package com.smartcity.service;

import jakarta.mail.MessagingException;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "app.password-reset.email-enabled", havingValue = "true")
public class PasswordResetMailer {
    private final JavaMailSender mailSender;
    private final String from;
    private final boolean sendGrid;

    public PasswordResetMailer(JavaMailSender mailSender, @Value("${app.mail.from}") String from,
                               @Value("${spring.mail.host}") String smtpHost) {
        this.mailSender = mailSender;
        this.from = from;
        this.sendGrid = "smtp.sendgrid.net".equalsIgnoreCase(smtpHost);
    }

    public void send(String recipient, String resetLink, String resetCode) throws MessagingException {
        var message = mailSender.createMimeMessage();
        var mail = new MimeMessageHelper(message, StandardCharsets.UTF_8.name());
        mail.setFrom(from);
        mail.setTo(recipient);
        mail.setSubject("Reset your Smart City password");
        mail.setText("""
                Open the reset page and paste your one-time code. The code expires in 30 minutes.

                %s

                Reset code: %s

                If you did not request a reset, you can ignore this email.
                """.formatted(resetLink, resetCode));
        if (sendGrid) message.setHeader("X-SMTPAPI",
                "{\"filters\":{\"clicktrack\":{\"settings\":{\"enable\":0}},\"opentrack\":{\"settings\":{\"enable\":0}}}}");
        mailSender.send(message);
    }
}
