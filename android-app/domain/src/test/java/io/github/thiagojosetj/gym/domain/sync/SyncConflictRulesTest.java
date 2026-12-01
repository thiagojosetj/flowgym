package io.github.thiagojosetj.gym.domain.sync;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SyncConflictRulesTest {

    @Test
    public void mapsEachSyncEntityTypeToItsDocumentedStrategy() {
        assertEquals(ConflictStrategy.CONFLICT_COPY,
                SyncConflictRules.strategyFor(SyncEntityType.WORKOUT_TEMPLATE));
        assertEquals(ConflictStrategy.CONFLICT_COPY,
                SyncConflictRules.strategyFor(SyncEntityType.CUSTOM_EXERCISE));
        assertEquals(ConflictStrategy.CONFLICT_COPY,
                SyncConflictRules.strategyFor(SyncEntityType.ROUTINE));
        assertEquals(ConflictStrategy.SERVER_WINS_ARCHIVE_LOCAL,
                SyncConflictRules.strategyFor(SyncEntityType.WORKOUT_SESSION));
        assertEquals(ConflictStrategy.SERVER_WINS_ARCHIVE_LOCAL,
                SyncConflictRules.strategyFor(SyncEntityType.GOAL));
        assertEquals(ConflictStrategy.LWW_WITH_WARNING,
                SyncConflictRules.strategyFor(SyncEntityType.BODY_MEASUREMENT));
        assertEquals(ConflictStrategy.LWW_SILENT,
                SyncConflictRules.strategyFor(SyncEntityType.USER_SETTING));
        assertEquals(ConflictStrategy.APPEND_ONLY_UNION,
                SyncConflictRules.strategyFor(SyncEntityType.ROUTINE_ADJUSTMENT));
        assertEquals(ConflictStrategy.APPEND_ONLY_UNION,
                SyncConflictRules.strategyFor(SyncEntityType.PERSONAL_RECORD));
        assertEquals(ConflictStrategy.APPEND_ONLY_UNION,
                SyncConflictRules.strategyFor(SyncEntityType.USER_ACHIEVEMENT));
    }

    @Test
    public void conflictCopyNameIncludesDeviceLabelAndAvoidsNestedSuffixes() {
        assertEquals("Push A (conflito — Galaxy S24)",
                SyncConflictRules.conflictCopyName("Push A", "Galaxy S24"));
        assertEquals("Push A (conflito)",
                SyncConflictRules.conflictCopyName("Push A", "   "));
        assertEquals("Push A (conflito — Pixel 9)",
                SyncConflictRules.conflictCopyName("Push A (conflito — Galaxy S24)", "Pixel 9"));
    }

    @Test
    public void marksSyncedOnlyWhenUpdatedAtDidNotAdvanceDuringPush() {
        assertTrue(SyncConflictRules.shouldMarkSynced(1_700_000_000_000L, 1_700_000_000_000L));
        assertFalse(SyncConflictRules.shouldMarkSynced(1_700_000_000_000L, 1_700_000_000_050L));
    }

    @Test
    public void requiresFullResyncOnlyWhenServerExpiredNonZeroCursor() {
        assertTrue(SyncConflictRules.requiresFullResync(true, 42L));
        assertFalse(SyncConflictRules.requiresFullResync(true, 0L));
        assertFalse(SyncConflictRules.requiresFullResync(false, 42L));
    }

    @Test
    public void wireNamesRoundTripAndFlagAppendOnlyCorrectly() {
        for (SyncEntityType type : SyncEntityType.values()) {
            assertEquals(type, SyncEntityType.fromWireName(type.wireName()));
        }
        assertTrue(SyncEntityType.ROUTINE_ADJUSTMENT.isAppendOnly());
        assertTrue(SyncEntityType.PERSONAL_RECORD.isAppendOnly());
        assertTrue(SyncEntityType.USER_ACHIEVEMENT.isAppendOnly());
        assertFalse(SyncEntityType.WORKOUT_TEMPLATE.isAppendOnly());
        assertFalse(SyncEntityType.USER_SETTING.hasServerVersion());
        assertTrue(SyncEntityType.WORKOUT_TEMPLATE.usesOptimisticVersion());
        assertFalse(SyncEntityType.BODY_MEASUREMENT.usesOptimisticVersion());
    }
}
