package io.github.thiagojosetj.gym.sync.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Purges tombstones older than the retention window (90 days by default, docs/SYNC.md §5.3) and
 * advances {@code sync_user_retention.min_valid_cursor} so clients with older cursors perform a
 * full resynchronization instead of missing deletions.
 */
@Service
public class TombstonePurgeService {

    private static final Logger log = LoggerFactory.getLogger(TombstonePurgeService.class);

    private final JdbcTemplate jdbcTemplate;
    private final SyncProperties properties;
    private final Clock clock;

    public TombstonePurgeService(
            JdbcTemplate jdbcTemplate,
            SyncProperties properties,
            Clock clock) {
        this.jdbcTemplate = jdbcTemplate;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public int purgeExpiredTombstones() {
        Instant now = clock.instant();
        Instant cutoff = now.minus(properties.tombstoneRetention());
        Timestamp cutoffTs = Timestamp.from(cutoff);
        Timestamp nowTs = Timestamp.from(now);

        List<AffectedUser> affectedUsers = jdbcTemplate.query(
                "SELECT sa.owner_user_id, COALESCE(MAX(cl.seq), 0) AS max_seq "
                        + "FROM sync_aggregate sa "
                        + "LEFT JOIN change_log cl "
                        + "  ON cl.owner_user_id = sa.owner_user_id "
                        + " AND cl.entity_type = sa.entity_type "
                        + " AND cl.entity_id = sa.entity_id "
                        + "WHERE sa.deleted_at IS NOT NULL AND sa.deleted_at < ? "
                        + "GROUP BY sa.owner_user_id",
                (rs, rowNum) -> new AffectedUser(
                        UUID.fromString(rs.getString("owner_user_id")),
                        rs.getLong("max_seq")),
                cutoffTs);

        int totalPurged = 0;
        for (AffectedUser user : affectedUsers) {
            jdbcTemplate.update(
                    "INSERT INTO sync_user_retention (owner_user_id, min_valid_cursor, last_purged_at) "
                            + "VALUES (?, ?, ?) "
                            + "ON CONFLICT (owner_user_id) DO UPDATE SET "
                            + "min_valid_cursor = GREATEST(sync_user_retention.min_valid_cursor, EXCLUDED.min_valid_cursor), "
                            + "last_purged_at = EXCLUDED.last_purged_at",
                    user.ownerUserId(),
                    user.maxSeq(),
                    nowTs);

            int deletedAggregates = jdbcTemplate.update(
                    "DELETE FROM sync_aggregate "
                            + "WHERE owner_user_id = ? AND deleted_at IS NOT NULL AND deleted_at < ?",
                    user.ownerUserId(),
                    cutoffTs);
            totalPurged += deletedAggregates;

            if (user.maxSeq() > 0) {
                jdbcTemplate.update(
                        "DELETE FROM change_log WHERE owner_user_id = ? AND seq <= ?",
                        user.ownerUserId(),
                        user.maxSeq());
            }
        }
        if (totalPurged > 0) {
            log.info("sync_tombstone_purge users={} aggregates={}", affectedUsers.size(), totalPurged);
        }
        return totalPurged;
    }

    private record AffectedUser(UUID ownerUserId, long maxSeq) {
    }
}
