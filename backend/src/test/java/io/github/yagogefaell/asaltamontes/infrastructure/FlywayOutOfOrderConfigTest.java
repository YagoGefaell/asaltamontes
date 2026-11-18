package io.github.yagogefaell.asaltamontes.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.util.Properties;
import org.junit.jupiter.api.Test;

/** BUG-142: a migration merged after a higher one was applied must not stop the backend from starting. */
class FlywayOutOfOrderConfigTest {

    @Test
    void flywayAcceptsMigrationsMergedOutOfOrder() throws Exception {
        Properties props = new Properties();
        try (InputStream in = getClass().getResourceAsStream("/application.properties")) {
            assertThat(in).isNotNull();
            props.load(in);
        }
        assertThat(props.getProperty("spring.flyway.out-of-order")).isEqualTo("true");
    }
}
