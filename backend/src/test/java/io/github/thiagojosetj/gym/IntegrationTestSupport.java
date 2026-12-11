package io.github.thiagojosetj.gym;

import io.github.thiagojosetj.gym.shared.ratelimit.PublicRateLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestDoublesConfig.class)
public abstract class IntegrationTestSupport {

    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine")
            .withDatabaseName("flowgym_test")
            .withUsername("flowgym")
            .withPassword("flowgym");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("flowgym.auth.jwt-secret",
                () -> "test-only-hs256-signing-secret-at-least-32-bytes");
        registry.add("flowgym.auth.jwt-issuer", () -> "https://api.flowgym.test");
        registry.add("flowgym.auth.google-client-ids", () -> "test-google-client-id");
        registry.add("flowgym.sharing.public-base-url", () -> "https://flowgym.example");
        registry.add("flowgym.maintenance.scheduling-enabled", () -> "false");
    }

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected TestDoublesConfig.MutableTestClock testClock;

    @Autowired
    protected TestDoublesConfig.RecordingEmailDispatcher emailDispatcher;

    @Autowired
    protected TestDoublesConfig.StubGoogleIdTokenVerifier googleIdTokenVerifier;

    @Autowired
    protected PublicRateLimiter publicRateLimiter;

    @BeforeEach
    void resetDatabaseAndTestDoubles() {
        jdbcTemplate.execute(
                "TRUNCATE TABLE share_link, change_log, sync_event, sync_aggregate, sync_user_retention, "
                        + "password_reset_token, email_verification_token, "
                        + "refresh_token, user_credential, app_user CASCADE");
        testClock.reset(Instant.parse("2026-12-01T15:00:00Z"));
        emailDispatcher.clear();
        googleIdTokenVerifier.clear();
        publicRateLimiter.clear();
    }
}
