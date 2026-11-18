package io.github.yagogefaell.asaltamontes.infrastructure.sentry;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** Without a DSN there is no Sentry client, thread or filter (T27b). */
class SentryDisabledWithoutDsnTest {

    private final SentryDisabledWithoutDsn processor = new SentryDisabledWithoutDsn();

    @Test
    void excludesTheStarterWhenTheDsnIsMissingOrBlank() {
        for (MockEnvironment env : new MockEnvironment[] {new MockEnvironment(), new MockEnvironment().withProperty("sentry.dsn", "  ")}) {
            processor.postProcessEnvironment(env, null);
            assertThat(env.getProperty("spring.autoconfigure.exclude"))
                    .contains(SentryDisabledWithoutDsn.AUTO_CONFIGURATION);
        }
    }

    @Test
    void keepsExistingExclusions() {
        MockEnvironment env = new MockEnvironment().withProperty("spring.autoconfigure.exclude", "a.B");
        processor.postProcessEnvironment(env, null);
        assertThat(env.getProperty("spring.autoconfigure.exclude"))
                .isEqualTo("a.B," + SentryDisabledWithoutDsn.AUTO_CONFIGURATION);
    }

    @Test
    void leavesTheStarterOnWithADsn() {
        MockEnvironment env = new MockEnvironment().withProperty("sentry.dsn", "https://k@o1.ingest.de.sentry.io/1");
        processor.postProcessEnvironment(env, null);
        assertThat(env.getProperty("spring.autoconfigure.exclude")).isNull();
    }
}
