package rw.ragis.platform.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

class DatabaseUrlEnvironmentPostProcessorTest {

    private static StandardEnvironment env(Map<String, Object> values) {
        StandardEnvironment env = new StandardEnvironment();
        env.getPropertySources().addFirst(new MapPropertySource("test", values));
        return env;
    }

    @Test
    void neonConnectionStringsBecomeJdbcSettings() {
        StandardEnvironment env = env(Map.of("DATABASE_URL_UNPOOLED",
                "postgresql://neondb_owner:p%40ss:w0rd@ep-cool-name-123.eu-central-1.aws.neon.tech/neondb?sslmode=require&channel_binding=require",
                "DATABASE_URL", "postgresql://neondb_owner:x@ep-cool-name-123-pooler.eu-central-1.aws.neon.tech/neondb"));
        new DatabaseUrlEnvironmentPostProcessor().postProcessEnvironment(env, null);
        assertThat(env.getProperty("RAGIS_DB_URL"))
                .isEqualTo("jdbc:postgresql://ep-cool-name-123.eu-central-1.aws.neon.tech/neondb?sslmode=require");
        assertThat(env.getProperty("RAGIS_DB_OWNER_USER")).isEqualTo("neondb_owner");
        assertThat(env.getProperty("RAGIS_DB_OWNER_PASSWORD")).isEqualTo("p@ss:w0rd");
    }

    @Test
    void explicitSettingsWinAndSslIsRequiredByDefault() {
        StandardEnvironment env = env(Map.of("RAGIS_DATABASE_URL", "postgres://owner:secret@db.example.test:5433/ragis",
                "RAGIS_DB_OWNER_USER", "explicit_owner"));
        new DatabaseUrlEnvironmentPostProcessor().postProcessEnvironment(env, null);
        assertThat(env.getProperty("RAGIS_DB_URL")).isEqualTo("jdbc:postgresql://db.example.test:5433/ragis?sslmode=require");
        assertThat(env.getProperty("RAGIS_DB_OWNER_USER")).isEqualTo("explicit_owner");
        assertThat(env.getProperty("RAGIS_DB_OWNER_PASSWORD")).isEqualTo("secret");
    }

    @Test
    void nothingChangesWithoutAConnectionStringAndBadInputFailsWithoutEchoingIt() {
        StandardEnvironment env = env(Map.of());
        new DatabaseUrlEnvironmentPostProcessor().postProcessEnvironment(env, null);
        assertThat(env.getProperty("RAGIS_DB_URL")).isNull();
        assertThatThrownBy(() -> DatabaseUrlEnvironmentPostProcessor.parse("mysql://u:topsecret@h/db"))
                .hasMessageNotContaining("topsecret");
        assertThat(DatabaseUrlEnvironmentPostProcessor.parse("postgresql://u:topsecret@h/db").toString())
                .doesNotContain("topsecret");
    }
}
