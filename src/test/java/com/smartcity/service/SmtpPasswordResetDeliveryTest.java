package com.smartcity.service;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.net.URI;
import java.util.Properties;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class SmtpPasswordResetDeliveryTest {
    @ParameterizedTest
    @ValueSource(strings = {"smtp.sendgrid.net", "smtp.gmail.com"})
    void sendsTokenFreeLinkAndSeparateCode(String smtpHost) throws Exception {
        var sender = mock(JavaMailSender.class);
        var message = new MimeMessage(Session.getInstance(new Properties()));
        when(sender.createMimeMessage()).thenReturn(message);

        var mailer = new PasswordResetMailer(sender, "support@example.test", smtpHost);
        new SmtpPasswordResetDelivery(mailer, Runnable::run,
                URI.create("https://smartcity.example.test"))
                .deliver("resident@example.test", "test-token");

        verify(sender).send(message);
        assertThat(message.getFrom()[0].toString()).isEqualTo("support@example.test");
        assertThat(message.getAllRecipients()[0].toString()).isEqualTo("resident@example.test");
        assertThat(message.getContent().toString())
                .contains("https://smartcity.example.test/account.html?tab=reset", "Reset code: test-token", "30 minutes")
                .doesNotContain("#token=", "?token=");
        String trackingHeader = message.getHeader("X-SMTPAPI", null);
        if (smtpHost.equals("smtp.gmail.com")) {
            assertThat(trackingHeader).isNull();
        } else {
            assertThat(trackingHeader).contains(
                "\"clicktrack\":{\"settings\":{\"enable\":0}}",
                "\"opentrack\":{\"settings\":{\"enable\":0}}");
        }
    }
}
