package io.github.thiagojosetj.gym.identity.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;

/**
 * Reclaims expired or consumed identity tokens older than {@link AuthProperties#expiredTokenRetention()}
 * while preserving revoked/expired refresh-token rows whose family still has an active token so
 * refresh-token reuse detection cannot be bypassed.
 *
 * <p>Never logs token hashes, emails, or user identifiers — only aggregate counts.
 */
@Service
public class AuthTokenPurgeService {

    private static final Logger log = LoggerFactory.getLogger(AuthTokenPurgeService.class);

    private final JdbcTemplate jdbcTemplate;
    private final AuthProperties properties;
    private final Clock clock;

    public AuthTokenPurgeService(
            JdbcTemplate jdbcTemplate,
            AuthProperties properties,
            Clock clock) {
        this.jdbcTemplate = jdbcTemplate;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public PurgeResult purgeExpiredTokens() {
        Instant now = clock.instant();
        Instant cutoff = now.minus(properties.expiredTokenRetention());
        Timestamp cutoffTs = Timestamp.from(cutoff);
        Timestamp nowTs = Timestamp.from(now);

        int refreshTokens = jdbcTemplate.update(
                "DELETE FROM refresh_token rt "
                        + "WHERE (rt.expires_at < ? OR (rt.revoked_at IS NOT NULL AND rt.revoked_at < ?)) "
                        + "  AND NOT EXISTS ("
                        + "      SELECT 1 FROM refresh_token sibling "
                        + "      WHERE sibling.family_id = rt.family_id "
                        + "        AND sibling.revoked_at IS NULL "
                        + "        AND sibling.expires_at > ?"
                        + "  )",
                cutoffTs,
                cutoffTs,
                nowTs);

        int emailVerificationTokens = jdbcTemplate.update(
                "DELETE FROM email_verification_token "
                        + "WHERE expires_at < ? OR (used_at IS NOT NULL AND used_at < ?)",
                cutoffTs,
                cutoffTs);

        int passwordResetTokens = jdbcTemplate.update(
                "DELETE FROM password_reset_token "
                        + "WHERE expires_at < ? OR (used_at IS NOT NULL AND used_at < ?)",
                cutoffTs,
                cutoffTs);

        PurgeResult result = new PurgeResult(refreshTokens, emailVerificationTokens, passwordResetTokens);
        if (result.total() > 0) {
            log.info("auth_token_purge refreshTokens={} emailVerificationTokens={} passwordResetTokens={}",
                    refreshTokens, emailVerificationTokens, passwordResetTokens);
        }
        return result;
    }

    public record PurgeResult(int refreshTokens, int emailVerificationTokens, int passwordResetTokens) {
        public int total() {
            return refreshTokens + emailVerificationTokens + passwordResetTokens;
        }
    }
}
