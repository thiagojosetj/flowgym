package io.github.thiagojosetj.gym.domain.session;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.thiagojosetj.gym.domain.achievement.UnlockedBadge;
import io.github.thiagojosetj.gym.domain.progress.PersonalRecordEntry;

/**
 * What the user sees right after finishing (ACT-09 / HIS-01).
 *
 * @param totalMs              end - start
 * @param effectiveMs          total minus the pauses
 * @param performedSets        sets confirmed as done
 * @param skippedSets          sets the user did not perform (kept in history as planned-but-not-done)
 * @param totalReps            repetitions of every performed set, both sides counted (section 9)
 * @param durationSeconds      time under tension of performed timed sets
 * @param volumeGrams          load volume, section 9 - body weight and timed sets are NOT in here
 * @param setsOutsideVolume    performed sets that legitimately have no load volume, so the screen can
 *                             say so instead of letting the total look complete
 * @param achievedRecords      non-baseline personal records broken in this session (PRODUCT_SPEC §10)
 * @param unlockedAchievements achievement tiers unlocked on this session (PRODUCT_SPEC §13)
 */
public record SessionSummary(
        String sessionId,
        String name,
        long totalMs,
        long effectiveMs,
        int exercises,
        int performedSets,
        int skippedSets,
        int totalReps,
        int durationSeconds,
        long volumeGrams,
        int setsOutsideVolume,
        List<PersonalRecordEntry> achievedRecords,
        List<UnlockedBadge> unlockedAchievements) {

    public SessionSummary {
        achievedRecords = achievedRecords == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(achievedRecords));
        unlockedAchievements = unlockedAchievements == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(unlockedAchievements));
    }

    /** Backwards-compatible constructor with PRs and no unlocked badges attached. */
    public SessionSummary(
            String sessionId,
            String name,
            long totalMs,
            long effectiveMs,
            int exercises,
            int performedSets,
            int skippedSets,
            int totalReps,
            int durationSeconds,
            long volumeGrams,
            int setsOutsideVolume,
            List<PersonalRecordEntry> achievedRecords) {
        this(sessionId, name, totalMs, effectiveMs, exercises, performedSets, skippedSets,
                totalReps, durationSeconds, volumeGrams, setsOutsideVolume,
                achievedRecords, Collections.emptyList());
    }

    /** Backwards-compatible constructor with no PR milestones or badges attached. */
    public SessionSummary(
            String sessionId,
            String name,
            long totalMs,
            long effectiveMs,
            int exercises,
            int performedSets,
            int skippedSets,
            int totalReps,
            int durationSeconds,
            long volumeGrams,
            int setsOutsideVolume) {
        this(sessionId, name, totalMs, effectiveMs, exercises, performedSets, skippedSets,
                totalReps, durationSeconds, volumeGrams, setsOutsideVolume,
                Collections.emptyList(), Collections.emptyList());
    }

    public static SessionSummary of(ActiveSession session, long now) {
        SessionVolume.Totals totals = session.totals();
        int skipped = 0;
        for (SessionExercise exercise : session.exercises()) {
            for (LoggedSet set : exercise.sets()) {
                if (set.status() == SetStatus.SKIPPED) {
                    skipped++;
                }
            }
        }
        SessionHeader header = session.header();
        return new SessionSummary(
                header.id(),
                header.name(),
                header.clock().totalMs(now),
                header.clock().effectiveMs(now),
                session.exercises().size(),
                session.completedSets(),
                skipped,
                totals.totalReps(),
                totals.durationSeconds(),
                totals.loadGrams(),
                totals.excludedSets(),
                Collections.emptyList(),
                Collections.emptyList());
    }

    public SessionSummary withAchievedRecords(List<PersonalRecordEntry> records) {
        return new SessionSummary(sessionId, name, totalMs, effectiveMs, exercises, performedSets,
                skippedSets, totalReps, durationSeconds, volumeGrams, setsOutsideVolume,
                records, unlockedAchievements);
    }

    public SessionSummary withUnlockedAchievements(List<UnlockedBadge> badges) {
        return new SessionSummary(sessionId, name, totalMs, effectiveMs, exercises, performedSets,
                skippedSets, totalReps, durationSeconds, volumeGrams, setsOutsideVolume,
                achievedRecords, badges);
    }

    public boolean hasVolume() {
        return volumeGrams > 0;
    }

    public boolean hasAchievedRecords() {
        return !achievedRecords.isEmpty();
    }

    public boolean hasUnlockedAchievements() {
        return !unlockedAchievements.isEmpty();
    }
}
