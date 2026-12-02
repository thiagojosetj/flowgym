package io.github.thiagojosetj.gym;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FlywayMigrationTest extends IntegrationTestSupport {

    @Test
    void appliesV1MigrationAndValidatesExpectedTables() {
        List<String> tables = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema = 'public' ORDER BY table_name",
                String.class);

        assertThat(tables).contains(
                "app_user",
                "catalog_release",
                "change_log",
                "email_verification_token",
                "flyway_schema_history",
                "password_reset_token",
                "refresh_token",
                "share_link",
                "sync_aggregate",
                "sync_event",
                "sync_user_retention",
                "user_credential");
    }

    @Test
    void enforcesCredentialPayloadAndUniqueEmailConstraintsInPostgres() {
        UUID userId = UUID.randomUUID();
        Timestamp now = Timestamp.from(Instant.parse("2026-12-01T15:00:00Z"));

        jdbcTemplate.update(
                "INSERT INTO app_user (id, email, email_normalized, email_verified, created_at, updated_at) "
                        + "VALUES (?, ?, ?, false, ?, ?)",
                userId, "Athlete@FlowGym.app", "athlete@flowgym.app", now, now);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO app_user (id, email, email_normalized, email_verified, created_at, updated_at) "
                        + "VALUES (?, ?, ?, false, ?, ?)",
                UUID.randomUUID(), "ATHLETE@flowgym.app", "athlete@flowgym.app", now, now))
                .isInstanceOf(DataIntegrityViolationException.class);

        // PASSWORD credential without password_hash must violate chk_user_credential_payload
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO user_credential (id, user_id, provider, provider_subject, password_hash, created_at, updated_at) "
                        + "VALUES (?, ?, 'PASSWORD', NULL, NULL, ?, ?)",
                UUID.randomUUID(), userId, now, now))
                .isInstanceOf(DataIntegrityViolationException.class);

        // share_link expires_at must be strictly after created_at (chk_share_link_expiration)
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO share_link (id, owner_user_id, kind, source_id, title, share_code, "
                        + "share_token, include_planned_weights, include_notes, snapshot, created_at, expires_at) "
                        + "VALUES (?, ?, 'WORKOUT_TEMPLATE', 'src-1', 'Push', 'ABCD2345', 'tok-123', "
                        + "false, false, '{}'::jsonb, ?, ?)",
                UUID.randomUUID(), userId, now, now))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
