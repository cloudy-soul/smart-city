package com.smartcity.config;

import com.smartcity.service.PasswordResetDelivery;
import com.smartcity.service.PasswordResetMailer;
import com.smartcity.service.SendGridPasswordResetDelivery;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import java.net.URI;
import java.util.Set;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "app.password-reset.email-enabled", havingValue = "true")
public class SendGridResetMailConfig {
    @Bean
    ThreadPoolTaskExecutor resetEmailExecutor() {
        var executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(32);
        executor.setThreadNamePrefix("reset-email-");
        return executor;
    }

    @Bean
    PasswordResetDelivery sendGridResetDelivery(
            @Qualifier("resetEmailExecutor") ThreadPoolTaskExecutor executor,
            @Value("${SENDGRID_API_KEY:}") String apiKey,
            @Value("${app.mail.from}") String from,
            PasswordResetMailer mailer,
            @Value("${APP_PUBLIC_ORIGIN:}") String origin, Environment environment) {
        if (apiKey.isBlank() || apiKey.chars().anyMatch(Character::isWhitespace)) {
            throw new IllegalStateException("Set SENDGRID_API_KEY to an active SendGrid Mail Send key.");
        }
        try {
            var address = new InternetAddress(from, true);
            address.validate();
            if (address.getPersonal() != null || address.isGroup()) throw new AddressException();
        } catch (AddressException ex) {
            throw new IllegalStateException("Set MAIL_FROM to a verified sender address.");
        }
        URI publicOrigin = validateOrigin(origin, environment.acceptsProfiles(Profiles.of("prod")));

        return new SendGridPasswordResetDelivery(mailer, executor, publicOrigin);
    }

    static URI validateOrigin(String origin, boolean production) {
        String error = "Set APP_PUBLIC_ORIGIN to an HTTPS origin, or to localhost HTTP for local testing.";
        URI uri;
        try {
            uri = URI.create(origin);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException(error);
        }
        String host = uri.getHost();
        boolean localHttp = !production && host != null
                && Set.of("localhost", "127.0.0.1", "[::1]").stream().anyMatch(host::equalsIgnoreCase)
                && "http".equalsIgnoreCase(uri.getScheme());
        if (host == null || !("https".equalsIgnoreCase(uri.getScheme()) || localHttp)
                || uri.getRawUserInfo() != null || uri.getRawQuery() != null
                || uri.getRawFragment() != null
                || !(uri.getPath().isEmpty() || uri.getPath().equals("/"))) {
            throw new IllegalStateException(error);
        }
        return uri;
    }
}
