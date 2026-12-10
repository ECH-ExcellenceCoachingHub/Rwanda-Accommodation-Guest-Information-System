package rw.ragis;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Full application against a real PostGIS database. Flyway migrates as the owner (container
 * superuser) and the application connects as the least-privilege {@code ragis_app} role, exactly as
 * in deployment - so missing grants fail the tests. Redis holds rate-limit counters. The containers
 * are shared by all test classes.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class IntegrationTestBase {

    protected static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("postgis/postgis:17-3.7").asCompatibleSubstituteFor("postgres"))
            .withInitScript("db/test-init.sql");

    /** Rate-limit counters (same major version as the compose stack). */
    protected static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7.4-alpine"))
            .withExposedPorts(6379);

    /** Generated once per JVM: every cached application context must share the same keys. */
    private static final String TEST_ENCRYPTION_KEY = randomKey();
    private static final String TEST_BLIND_INDEX_KEY = randomKey();
    private static final String TEST_QR_SIGNING_KEY = randomKey();

    static {
        POSTGRES.start();
        REDIS.start();
    }

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", () -> "ragis_app");
        registry.add("spring.datasource.password", () -> "ragis_app_test");
        registry.add("spring.flyway.url", POSTGRES::getJdbcUrl);
        registry.add("spring.flyway.user", POSTGRES::getUsername);
        registry.add("spring.flyway.password", POSTGRES::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        // Fresh random personal-data keys per test run: no key material in the repository.
        registry.add("ragis.security.personal-data.encryption-keys.k1", () -> TEST_ENCRYPTION_KEY);
        registry.add("ragis.security.personal-data.blind-index-key", () -> TEST_BLIND_INDEX_KEY);
        registry.add("ragis.self-registration.signing-key", () -> TEST_QR_SIGNING_KEY);
    }

    private static String randomKey() {
        byte[] key = new byte[32];
        new java.security.SecureRandom().nextBytes(key);
        return java.util.Base64.getEncoder().encodeToString(key);
    }

    /** Tokens are injected per request via {@link TestUsers}; no IdP is contacted. */
    @MockitoBean
    protected JwtDecoder jwtDecoder;

    @Autowired
    protected MockMvc mvc;
}
