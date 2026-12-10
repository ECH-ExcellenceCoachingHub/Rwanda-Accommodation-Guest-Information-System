package rw.ragis.platform.internal;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * Accepts a PostgreSQL connection string as issued by managed providers such as Neon
 * ({@code postgresql://user:password@host/db?sslmode=require}) and turns it into the JDBC settings
 * RAGIS uses. Looked up, in order, in {@code RAGIS_DATABASE_URL} and {@code DATABASE_URL_UNPOOLED}
 * (Neon's direct endpoint; the pooled {@code DATABASE_URL} is ignored because Flyway needs
 * session-level locks that a transaction pooler does not provide).
 *
 * <p>If {@code RAGIS_DB_URL} itself holds such a {@code postgresql://} string, it is converted in place.
 * Otherwise it only fills gaps: explicit {@code RAGIS_DB_URL}, {@code RAGIS_DB_OWNER_USER} and
 * {@code RAGIS_DB_OWNER_PASSWORD} always win. The user in the connection string is the schema owner
 * that runs migrations; the runtime role ({@code RAGIS_APP_DB_USER}/{@code RAGIS_APP_DB_PASSWORD})
 * stays separate. The password is never logged.
 */
public class DatabaseUrlEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    static final List<String> SOURCES = List.of("RAGIS_DATABASE_URL", "DATABASE_URL_UNPOOLED");

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        // A provider connection string pasted into RAGIS_DB_URL itself is converted too.
        String explicit = environment.getProperty("RAGIS_DB_URL");
        if (explicit != null && (explicit.strip().startsWith("postgresql://") || explicit.strip().startsWith("postgres://"))) {
            Parsed p = parse(explicit);
            Map<String, Object> converted = new HashMap<>();
            converted.put("RAGIS_DB_URL", p.jdbcUrl());
            putIfMissing(environment, converted, "RAGIS_DB_OWNER_USER", p.user());
            putIfMissing(environment, converted, "RAGIS_DB_OWNER_PASSWORD", p.password());
            environment.getPropertySources().addFirst(new MapPropertySource("ragisDatabaseUrlConverted", converted));
            return;
        }
        String raw = SOURCES.stream().map(environment::getProperty).filter(v -> v != null && !v.isBlank())
                .findFirst().orElse(null);
        if (raw == null) {
            return;
        }
        Map<String, Object> derived = new HashMap<>();
        Parsed p = parse(raw);
        putIfMissing(environment, derived, "RAGIS_DB_URL", p.jdbcUrl());
        putIfMissing(environment, derived, "RAGIS_DB_OWNER_USER", p.user());
        putIfMissing(environment, derived, "RAGIS_DB_OWNER_PASSWORD", p.password());
        if (!derived.isEmpty()) {
            environment.getPropertySources().addLast(new MapPropertySource("ragisDatabaseUrl", derived));
        }
    }

    private static void putIfMissing(ConfigurableEnvironment env, Map<String, Object> target, String key, String value) {
        String existing = env.getProperty(key);
        if ((existing == null || existing.isBlank()) && value != null) {
            target.put(key, value);
        }
    }

    record Parsed(String jdbcUrl, String user, String password) {
        @Override
        public String toString() {
            return "Parsed[" + jdbcUrl + ", user=" + user + ", password=***]";
        }
    }

    static Parsed parse(String raw) {
        URI uri;
        try {
            uri = URI.create(raw.strip());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("The database connection string is not a valid URI");
        }
        String scheme = uri.getScheme();
        if (!"postgresql".equals(scheme) && !"postgres".equals(scheme)) {
            throw new IllegalStateException("The database connection string must start with postgresql://");
        }
        if (uri.getHost() == null || uri.getPath() == null || uri.getPath().length() < 2) {
            throw new IllegalStateException("The database connection string needs a host and a database name");
        }
        String user = null;
        String password = null;
        if (uri.getRawUserInfo() != null) {
            String[] parts = uri.getRawUserInfo().split(":", 2);
            user = decode(parts[0]);
            password = parts.length > 1 ? decode(parts[1]) : null;
        }
        List<String> params = new ArrayList<>();
        boolean hasSslMode = false;
        if (uri.getRawQuery() != null) {
            for (String param : uri.getRawQuery().split("&")) {
                String name = param.split("=", 2)[0];
                if (name.equals("channel_binding")) {
                    continue; // libpq-only parameter; the JDBC driver negotiates SCRAM on its own
                }
                hasSslMode |= name.equals("sslmode");
                params.add(param);
            }
        }
        if (!hasSslMode) {
            params.add("sslmode=require"); // managed databases are reached over the internet
        }
        String port = uri.getPort() > 0 ? ":" + uri.getPort() : "";
        String jdbc = "jdbc:postgresql://" + uri.getHost() + port + uri.getRawPath() + "?" + String.join("&", params);
        return new Parsed(jdbc, user, password);
    }

    private static String decode(String s) {
        return URLDecoder.decode(s, StandardCharsets.UTF_8);
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
