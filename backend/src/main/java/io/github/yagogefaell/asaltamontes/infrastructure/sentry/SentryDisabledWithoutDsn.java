package io.github.yagogefaell.asaltamontes.infrastructure.sentry;

import java.util.Map;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * An EMPTY {@code SENTRY_DSN} (what docker-compose passes when it is not set) still counts as "property present" for
 * the Sentry starter and would register its filters and beans. Without a DSN (T27b) the starter is excluded, so there
 * is no client, no thread and no filter.
 */
public class SentryDisabledWithoutDsn implements EnvironmentPostProcessor {

    static final String AUTO_CONFIGURATION = "io.sentry.spring.boot.jakarta.SentryAutoConfiguration";
    static final String SOURCE_NAME = "sentryDisabledWithoutDsn";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        String dsn = environment.getProperty("sentry.dsn");
        if (dsn != null && !dsn.isBlank()) {
            return;
        }
        String excluded = environment.getProperty("spring.autoconfigure.exclude", "");
        String value = excluded.isBlank() ? AUTO_CONFIGURATION : excluded + "," + AUTO_CONFIGURATION;
        environment.getPropertySources().addFirst(new MapPropertySource(SOURCE_NAME,
                Map.of("spring.autoconfigure.exclude", value)));
    }
}
