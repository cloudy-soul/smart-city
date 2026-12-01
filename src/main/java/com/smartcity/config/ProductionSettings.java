package com.smartcity.config;

import java.util.regex.Pattern;
import java.nio.file.Path;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Profiles;

public class ProductionSettings implements EnvironmentPostProcessor {
    private static final Pattern PG_CREDENTIAL = Pattern.compile("(?i)[?&](user|password)=");

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (!environment.acceptsProfiles(Profiles.of("prod"))) return;

        for (String name : new String[]{"DATABASE_URL", "DB_USER", "DB_PASSWORD", "CV_STORAGE_DIR"}) {
            String value = environment.getProperty(name);
            if (value == null || value.isBlank()) {
                throw new IllegalStateException("Missing required production setting " + name);
            }
        }
        String database = environment.getRequiredProperty("DATABASE_URL");
        if (!database.startsWith("jdbc:postgresql://") || database.matches("jdbc:postgresql://[^/?]*@.*")
                || PG_CREDENTIAL.matcher(database).find()) {
            throw new IllegalStateException("DATABASE_URL must be a PostgreSQL JDBC URL without embedded credentials.");
        }
        try {
            if (Path.of(environment.getRequiredProperty("CV_STORAGE_DIR")).isAbsolute()) return;
        } catch (java.nio.file.InvalidPathException ignored) {
            // Keep filesystem values out of startup diagnostics.
        }
        throw new IllegalStateException("CV_STORAGE_DIR must be an absolute path.");
    }
}
