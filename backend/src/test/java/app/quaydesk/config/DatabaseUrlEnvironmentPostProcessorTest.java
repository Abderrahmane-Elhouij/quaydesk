package app.quaydesk.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.Test;

class DatabaseUrlEnvironmentPostProcessorTest {

    @Test
    void managedPostgresUrlBecomesJdbcSettings() {
        Map<String, Object> props = DatabaseUrlEnvironmentPostProcessor.toSpringProperties(
                "postgresql://quaydesk_owner:p%40ss%3Aword@ep-calm-sea-123.eu-central-1.aws.neon.tech/quaydesk?sslmode=require");

        assertThat(props).containsEntry("spring.datasource.url",
                "jdbc:postgresql://ep-calm-sea-123.eu-central-1.aws.neon.tech/quaydesk?sslmode=require");
        assertThat(props).containsEntry("spring.datasource.username", "quaydesk_owner");
        assertThat(props).containsEntry("spring.datasource.password", "p@ss:word");
    }

    @Test
    void keepsAnExplicitPort() {
        Map<String, Object> props = DatabaseUrlEnvironmentPostProcessor.toSpringProperties(
                "postgres://app:secret@db.internal:6543/app");
        assertThat(props).containsEntry("spring.datasource.url", "jdbc:postgresql://db.internal:6543/app");
    }

    @Test
    void rejectsOtherDatabases() {
        assertThatThrownBy(() -> DatabaseUrlEnvironmentPostProcessor.toSpringProperties("mysql://a:b@host/db"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
