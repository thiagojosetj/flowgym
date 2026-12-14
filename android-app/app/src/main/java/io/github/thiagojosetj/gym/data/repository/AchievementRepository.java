package io.github.thiagojosetj.gym.data.repository;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.dao.AchievementDao;
import io.github.thiagojosetj.gym.data.local.dao.RoutineDao;
import io.github.thiagojosetj.gym.data.local.dao.SessionDao;
import io.github.thiagojosetj.gym.data.local.entity.AchievementDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.AchievementTierEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserAchievementEntity;
import io.github.thiagojosetj.gym.data.local.row.SessionHeaderRow;
import io.github.thiagojosetj.gym.domain.achievement.AchievementDefinition;
import io.github.thiagojosetj.gym.domain.achievement.AchievementEvaluation;
import io.github.thiagojosetj.gym.domain.achievement.AchievementEvaluator;
import io.github.thiagojosetj.gym.domain.achievement.AchievementProgress;
import io.github.thiagojosetj.gym.domain.achievement.AchievementStats;
import io.github.thiagojosetj.gym.domain.achievement.AchievementTier;
import io.github.thiagojosetj.gym.domain.achievement.UnlockedAchievement;
import io.github.thiagojosetj.gym.domain.achievement.UnlockedBadge;
import io.github.thiagojosetj.gym.domain.routine.AdherenceMetrics;
import io.github.thiagojosetj.gym.domain.routine.ConsistencyMetrics;
import io.github.thiagojosetj.gym.domain.routine.Routine;
import io.github.thiagojosetj.gym.domain.session.ActiveSession;
import io.github.thiagojosetj.gym.domain.session.LoggedSet;
import io.github.thiagojosetj.gym.domain.session.SessionExercise;
import io.github.thiagojosetj.gym.domain.session.SessionVolume;
import io.github.thiagojosetj.gym.domain.util.IdGenerator;

/**
 * Evaluates and persists progressive achievements (PRODUCT_SPEC §13).
 *
 * <p>Unlocked tiers are stored in {@code user_achievement} and are never revoked when sessions are
 * deleted (PRODUCT_SPEC §18 Q5). Progress toward un-unlocked tiers is computed dynamically from the
 * surviving training history using the domain rules ({@link SessionVolume},
 * {@link ConsistencyMetrics}, {@link AdherenceMetrics}).
 */
public final class AchievementRepository {

    private final AppDatabase database;
    private final AchievementDao dao;
    private final SessionDao sessionDao;
    private final RoutineDao routineDao;
    private final UserRepository users;
    private final AppExecutors executors;
    private final Clock clock;
    private final Supplier<ZoneId> zone;
    private final IdGenerator ids;

    public AchievementRepository(
            AppDatabase database,
            UserRepository users,
            AppExecutors executors,
            Clock clock,
            Supplier<ZoneId> zone,
            IdGenerator ids) {
        this.database = database;
        this.dao = database.achievementDao();
        this.sessionDao = database.sessionDao();
        this.routineDao = database.routineDao();
        this.users = users;
        this.executors = executors;
        this.clock = clock;
        this.zone = zone;
        this.ids = ids;
    }

    /** Idempotent start-up seed for the bundled achievement definitions and tiers. */
    public void ensureDefinitionsSync() {
        database.runInTransaction(() -> {
            dao.insertDefinitions(BundledAchievements.definitionEntities());
            dao.insertTiers(BundledAchievements.tierEntities());
        });
    }

    /**
     * Evaluates achievements after a session finishes and persists every newly reached tier inside
     * the caller's transaction. Returns badges unlocked in this call, sorted by display order.
     */
    public List<UnlockedBadge> evaluateAndUnlockSync(String ownerUserId, String sessionId,
                                                     long nowMillis) {
        ensureDefinitionsSync();
        List<AchievementDefinition> definitions = loadDefinitions();
        if (definitions.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, UnlockedAchievement> existing = loadExistingByTierId(ownerUserId);
        // Not LocalDate.ofInstant: that overload only exists from API 34 (ADR-0004).
        LocalDate today = Instant.ofEpochMilli(nowMillis).atZone(zone.get()).toLocalDate();
        AchievementStats stats = computeStatsSync(ownerUserId, today);
        AchievementEvaluation evaluation = AchievementEvaluator.evaluate(
                definitions, stats, existing);

        if (evaluation.newlyUnlocked().isEmpty()) {
            return Collections.emptyList();
        }

        List<UserAchievementEntity> rows = new ArrayList<>(evaluation.newlyUnlocked().size());
        List<UnlockedBadge> badges = new ArrayList<>(evaluation.newlyUnlocked().size());
        for (AchievementEvaluation.NewlyUnlocked unlocked : evaluation.newlyUnlocked()) {
            AchievementDefinition def = unlocked.definition();
            AchievementTier tier = unlocked.tier();

            UserAchievementEntity entity = new UserAchievementEntity();
            entity.id = ids.newId();
            entity.ownerUserId = ownerUserId;
            entity.definitionId = def.id();
            entity.tierId = tier.id();
            entity.unlockedAt = nowMillis;
            entity.sessionId = sessionId;
            rows.add(entity);

            badges.add(new UnlockedBadge(
                    def.id(),
                    tier.id(),
                    def.name(),
                    tier.name(),
                    tier.level(),
                    def.category(),
                    nowMillis));
        }
        dao.insertUnlocked(rows);
        return Collections.unmodifiableList(badges);
    }

    /** Badges originally unlocked on {@code sessionId}, in tier order. */
    public List<UnlockedBadge> findUnlockedBySessionSync(String sessionId) {
        if (sessionId == null || sessionId.isEmpty()) {
            return Collections.emptyList();
        }
        String ownerUserId = users.requireCurrentUserId();
        List<UserAchievementEntity> rows = dao.findUnlockedBySession(ownerUserId, sessionId);
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, AchievementDefinition> defsById = new HashMap<>();
        Map<String, AchievementTier> tiersById = new HashMap<>();
        for (AchievementDefinition def : loadDefinitions()) {
            defsById.put(def.id(), def);
            for (AchievementTier tier : def.tiers()) {
                tiersById.put(tier.id(), tier);
            }
        }
        List<UnlockedBadge> badges = new ArrayList<>(rows.size());
        for (UserAchievementEntity row : rows) {
            AchievementDefinition def = defsById.get(row.definitionId);
            AchievementTier tier = tiersById.get(row.tierId);
            if (def == null || tier == null) {
                continue;
            }
            badges.add(new UnlockedBadge(
                    def.id(),
                    tier.id(),
                    def.name(),
                    tier.name(),
                    tier.level(),
                    def.category(),
                    row.unlockedAt));
        }
        badges.sort(Comparator.comparingInt((UnlockedBadge b) -> {
            AchievementDefinition def = defsById.get(b.definitionId());
            return def == null ? Integer.MAX_VALUE : def.sortOrder();
        }).thenComparingInt(UnlockedBadge::level));
        return Collections.unmodifiableList(badges);
    }

    /**
     * Observes full progressive achievement status for the current user using one trigger query +
     * {@code Transformations.switchMap} so partial states cannot overtake newer computations.
     */
    public LiveData<List<AchievementProgress>> observeProgress() {
        return Transformations.switchMap(dao.observeTrigger(), trigger -> {
            MutableLiveData<List<AchievementProgress>> result = new MutableLiveData<>();
            executors.runOnDisk(this::loadProgressSync, result::setValue,
                    error -> result.setValue(Collections.emptyList()));
            return result;
        });
    }

    /** Synchronous progress snapshot used both by live observers and direct tests. */
    public List<AchievementProgress> loadProgressSync() {
        ensureDefinitionsSync();
        List<AchievementDefinition> definitions = loadDefinitions();
        if (definitions.isEmpty()) {
            return Collections.emptyList();
        }
        String ownerUserId = users.requireCurrentUserId();
        Map<String, UnlockedAchievement> existing = loadExistingByTierId(ownerUserId);
        LocalDate today = Instant.ofEpochMilli(clock.millis()).atZone(zone.get()).toLocalDate();
        AchievementStats stats = computeStatsSync(ownerUserId, today);
        return AchievementEvaluator.evaluate(definitions, stats, existing).progress();
    }

    private List<AchievementDefinition> loadDefinitions() {
        List<AchievementDefinitionEntity> defEntities = dao.findActiveDefinitions();
        if (defEntities == null || defEntities.isEmpty()) {
            return Collections.emptyList();
        }
        List<AchievementTierEntity> tierEntities = dao.findAllTiers();
        Map<String, List<AchievementTier>> tiersByDef = new HashMap<>();
        if (tierEntities != null) {
            for (AchievementTierEntity tier : tierEntities) {
                tiersByDef.computeIfAbsent(tier.definitionId, k -> new ArrayList<>())
                        .add(new AchievementTier(tier.id, tier.level, tier.name, tier.threshold));
            }
        }
        List<AchievementDefinition> result = new ArrayList<>(defEntities.size());
        for (AchievementDefinitionEntity def : defEntities) {
            List<AchievementTier> tiers = tiersByDef.get(def.id);
            if (tiers == null || tiers.isEmpty()) {
                continue;
            }
            result.add(new AchievementDefinition(
                    def.id,
                    def.code,
                    def.category,
                    def.name,
                    def.description,
                    def.iconKey,
                    def.ruleType,
                    def.exerciseId,
                    def.sortOrder,
                    tiers));
        }
        return result;
    }

    private Map<String, UnlockedAchievement> loadExistingByTierId(String ownerUserId) {
        List<UserAchievementEntity> rows = dao.findUnlockedForUser(ownerUserId);
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, UnlockedAchievement> map = new LinkedHashMap<>(rows.size());
        for (UserAchievementEntity row : rows) {
            map.put(row.tierId, new UnlockedAchievement(
                    row.tierId,
                    row.definitionId,
                    row.unlockedAt,
                    row.sessionId));
        }
        return map;
    }

    private AchievementStats computeStatsSync(String ownerUserId, LocalDate today) {
        List<String> sessionIds = dao.findCompletedSessionIds(ownerUserId);
        int completedSessions = sessionIds == null ? 0 : sessionIds.size();
        long completedSets = 0L;
        long totalVolumeGrams = 0L;
        List<LocalDate> completedDates = new ArrayList<>(completedSessions);
        Map<String, Long> maxWeightByExercise = new HashMap<>();

        if (sessionIds != null) {
            for (String sessionId : sessionIds) {
                SessionHeaderRow header = sessionDao.findHeader(sessionId);
                if (header == null) {
                    continue;
                }
                LocalDate sessionDate = parseDateOrNull(header.localDate);
                if (sessionDate != null) {
                    completedDates.add(sessionDate);
                }
                ActiveSession session = SessionMapper.toSession(
                        header, sessionDao.findRows(sessionId), null);
                SessionVolume.Totals totals = session.totals();
                totalVolumeGrams += totals.loadGrams();

                for (SessionExercise exercise : session.exercises()) {
                    for (LoggedSet set : exercise.sets()) {
                        if (!set.isCompleted() || set.isWarmUp()) {
                            continue;
                        }
                        completedSets++;
                        if (exercise.trackingType().usesWeight()) {
                            recordMaxWeight(maxWeightByExercise, exercise.exerciseId(), set);
                            for (LoggedSet segment : set.segments()) {
                                if (segment.isCompleted()) {
                                    recordMaxWeight(
                                            maxWeightByExercise, exercise.exerciseId(), segment);
                                }
                            }
                        }
                    }
                }
            }
        }

        int consistencyLongest = ConsistencyMetrics.of(
                completedDates, today, DayOfWeek.MONDAY).longestDayStreak();
        int adherenceLongest = computeLongestAdherenceStreak(today);
        int totalPrs = dao.countNonBaselinePersonalRecords(ownerUserId);
        long totalVolumeKg = totalVolumeGrams / 1_000L;

        return new AchievementStats(
                completedSessions,
                completedSets,
                totalVolumeKg,
                consistencyLongest,
                adherenceLongest,
                totalPrs,
                maxWeightByExercise);
    }

    private int computeLongestAdherenceStreak(LocalDate today) {
        RoutineEntity active = routineDao.findActive();
        if (active == null) {
            return 0;
        }
        try {
            Routine routine = RoutineMapper.toRoutine(active, routineDao.findSlots(active.id));
            return AdherenceMetrics.of(
                    routine,
                    RoutineMapper.toAdjustments(routineDao.findAdjustments(active.id)),
                    RoutineMapper.toSessions(routineDao.findCompletedRoutineSessions()),
                    today).longestStreakDays();
        } catch (IllegalArgumentException | DateTimeParseException ignored) {
            return 0;
        }
    }

    private static void recordMaxWeight(Map<String, Long> maxByExercise, String exerciseId,
                                        LoggedSet set) {
        if (set.values().weight() == null) {
            return;
        }
        long grams = set.values().weight().grams();
        if (grams <= 0L) {
            return;
        }
        Long current = maxByExercise.get(exerciseId);
        if (current == null || grams > current) {
            maxByExercise.put(exerciseId, grams);
        }
    }

    @Nullable
    private static LocalDate parseDateOrNull(@Nullable String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(raw);
        } catch (DateTimeParseException malformed) {
            return null;
        }
    }
}
