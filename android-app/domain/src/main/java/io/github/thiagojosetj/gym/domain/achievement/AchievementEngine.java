package io.github.thiagojosetj.gym.domain.achievement;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Derives progress and the first session crossing each achievement threshold (PRODUCT_SPEC §13). */
public final class AchievementEngine {
    private AchievementEngine() {}

    public record Rule(String id, String type, String exerciseId) {}
    public record Tier(String id, String definitionId, long threshold) {}
    public record Session(String id, long endedAt, String localDate, long workingSets,
                          long volumeGrams, boolean planned, int personalRecords,
                          Map<String, Long> maxTotalLoadByExercise) {
        public Session {
            maxTotalLoadByExercise = maxTotalLoadByExercise == null ? Collections.emptyMap()
                    : Collections.unmodifiableMap(new HashMap<>(maxTotalLoadByExercise));
        }
    }
    public record Unlock(String tierId, String sessionId, long unlockedAt) {}
    public record Result(Map<String, Long> progress, List<Unlock> newlyUnlocked) {
        public Result {
            progress = Collections.unmodifiableMap(new LinkedHashMap<>(progress));
            newlyUnlocked = Collections.unmodifiableList(new ArrayList<>(newlyUnlocked));
        }
    }

    /** Progress is keyed by rule id. Existing unlocks are never emitted again or removed. */
    public static Result evaluate(List<Rule> rules, List<Tier> tiers, List<Session> sessions,
                                  Set<String> unlockedTierIds) {
        List<Rule> safeRules = rules == null ? Collections.emptyList() : rules;
        List<Tier> safeTiers = tiers == null ? Collections.emptyList() : tiers;
        List<Session> ordered = sessions == null ? new ArrayList<>() : new ArrayList<>(sessions);
        ordered.sort(Comparator.comparingLong(Session::endedAt).thenComparing(Session::id));
        Set<String> unlocked = unlockedTierIds == null ? new HashSet<>() : new HashSet<>(unlockedTierIds);
        Map<String, Long> progress = new LinkedHashMap<>();
        List<Unlock> changes = new ArrayList<>();
        for (Rule rule : safeRules) {
            progress.put(rule.id(), 0L);
        }
        Set<String> days = new HashSet<>();
        for (Session session : ordered) {
            if (session.workingSets() <= 0) continue;
            boolean newDay = session.localDate() != null && days.add(session.localDate());
            for (Rule rule : safeRules) {
                long previous = progress.get(rule.id());
                long value = switch (rule.type()) {
                    case "SESSION_COUNT" -> add(previous, 1);
                    case "TRAINING_DAYS" -> add(previous, newDay ? 1 : 0);
                    case "PLANNED_COUNT" -> add(previous, session.planned() ? 1 : 0);
                    case "WORKING_SETS" -> add(previous, session.workingSets());
                    case "VOLUME_G" -> add(previous, session.volumeGrams());
                    case "PR_COUNT" -> add(previous, session.personalRecords());
                    case "MAX_LOAD_G" -> maxLoad(previous, session, rule.exerciseId());
                    default -> previous;
                };
                progress.put(rule.id(), value);
                // A missing metric must never unlock a tier with a zero threshold.
                if (value <= 0) continue;
                for (Tier tier : safeTiers) {
                    if (rule.id().equals(tier.definitionId()) && tier.threshold() > 0
                            && value >= tier.threshold() && unlocked.add(tier.id())) {
                        changes.add(new Unlock(tier.id(), session.id(), session.endedAt()));
                    }
                }
            }
        }
        return new Result(progress, changes);
    }

    private static long add(long current, long amount) {
        if (amount <= 0) return current;
        return Long.MAX_VALUE - current < amount ? Long.MAX_VALUE : current + amount;
    }

    private static long maxLoad(long current, Session session, String exerciseId) {
        if (exerciseId == null) return current;
        Long load = session.maxTotalLoadByExercise().get(exerciseId);
        return load == null ? current : Math.max(current, load);
    }
}
