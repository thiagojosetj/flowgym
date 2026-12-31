package io.github.thiagojosetj.gym.data.repository;

import android.util.Log;

import androidx.annotation.WorkerThread;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.dao.AchievementDao;
import io.github.thiagojosetj.gym.data.local.entity.AchievementDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.AchievementTierEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserAchievementEntity;
import io.github.thiagojosetj.gym.domain.achievement.AchievementEngine;
import io.github.thiagojosetj.gym.domain.util.IdGenerator;

/** Progress follows visible history. An earned tier survives removal of its source (spec §18 Q5). */
public final class AchievementRepository {
    public record Card(String id, String name, String description, String iconKey, String type,
                       Long current, List<Level> levels) {}
    public record Level(String name, long threshold, Long unlockedAt, String sessionId,
                        String sessionDate) {}

    private final AppDatabase db;
    private final AchievementDao dao;
    private final UserRepository users;
    private final AppExecutors executors;
    private final IdGenerator ids;

    public AchievementRepository(AppDatabase db, UserRepository users, AppExecutors executors,
                                 IdGenerator ids) {
        this.db = db;
        this.dao = db.achievementDao();
        this.users = users;
        this.executors = executors;
        this.ids = ids;
    }

    public LiveData<List<Card>> observe() {
        return observe(false);
    }

    /** Summary only needs earned levels. It should never load the workout history a second time. */
    public LiveData<List<Card>> observeEarned() {
        return observe(true);
    }

    private LiveData<List<Card>> observe(boolean earnedOnly) {
        return Transformations.switchMap(dao.observeChanges(), ignored -> {
            MutableLiveData<List<Card>> cards = new MutableLiveData<>();
            executors.runOnDisk(() -> db.runInTransaction(() ->
                    earnedOnly ? earnedCards() : calculate(false)), cards::setValue,
                    unavailable -> cards.setValue(Collections.emptyList()));
            return cards;
        });
    }

    /** Called after a successful commit and again at startup to recover an interrupted evaluation. */
    @WorkerThread
    public void refreshAfterWorkout() {
        try {
            db.runInTransaction(() -> calculate(true));
        } catch (RuntimeException unavailable) {
            Log.w("Achievements", "Unlock evaluation deferred");
        }
    }

    private List<Card> calculate(boolean persist) {
        String owner = users.requireCurrentUserId();
        List<AchievementDefinitionEntity> definitions = dao.definitions();
        if (definitions.isEmpty()) return Collections.emptyList();
        List<AchievementEngine.Rule> rules = new ArrayList<>();
        Map<String, String> exerciseIds = new HashMap<>();
        for (AchievementDefinitionEntity d : definitions) {
            String exercise = null;
            if ("MAX_LOAD_G".equals(d.ruleType)) {
                try {
                    Object target = new JSONObject(d.ruleParams).get("exerciseId");
                    if (!(target instanceof String) || ((String) target).trim().isEmpty()) {
                        throw new JSONException("Exercise ID required");
                    }
                    exercise = (String) target;
                } catch (JSONException malformed) {
                    Log.w("Achievements", "Invalid load rule skipped");
                    continue;
                }
                exerciseIds.put(d.id, exercise);
            }
            rules.add(new AchievementEngine.Rule(d.id, d.ruleType, exercise));
        }
        List<AchievementTierEntity> tiers = dao.tiers();
        Map<String, String> parents = new HashMap<>();
        List<AchievementEngine.Tier> targets = new ArrayList<>();
        for (AchievementTierEntity tier : tiers) {
            parents.put(tier.id, tier.definitionId);
            targets.add(new AchievementEngine.Tier(tier.id, tier.definitionId, tier.threshold));
        }
        Map<String, UserAchievementEntity> earned = new HashMap<>();
        for (UserAchievementEntity a : dao.unlocked()) earned.put(a.tierId, a);
        List<AchievementEngine.Session> sessions = AchievementSessions.load(db);
        AchievementEngine.Result result = AchievementEngine.evaluate(rules, targets, sessions, earned.keySet());
        if (persist) {
            Map<String, String> days = new HashMap<>();
            for (AchievementEngine.Session s : sessions) days.put(s.id(), s.localDate());
            for (AchievementEngine.Unlock change : result.newlyUnlocked()) {
                UserAchievementEntity unlock = new UserAchievementEntity();
                unlock.id = ids.newId();
                unlock.ownerUserId = owner;
                unlock.definitionId = parents.get(change.tierId());
                unlock.tierId = change.tierId();
                unlock.unlockedAt = change.unlockedAt();
                unlock.sessionId = change.sessionId();
                unlock.sessionDate = days.get(change.sessionId());
                dao.insertUnlock(unlock);
            }
            return Collections.emptyList();
        }
        Map<String, Long> progress = new HashMap<>(result.progress());
        for (AchievementDefinitionEntity d : definitions) {
            // No known weight is different from a measured zero.
            if ("VOLUME_G".equals(d.ruleType)
                    && sessions.stream().noneMatch(s -> s.volumeGrams() >= 0)) progress.remove(d.id);
            if ("MAX_LOAD_G".equals(d.ruleType) && sessions.stream().noneMatch(s ->
                    s.maxTotalLoadByExercise().containsKey(exerciseIds.get(d.id)))) progress.remove(d.id);
        }
        return cards(definitions, tiers, earned, progress);
    }

    private List<Card> earnedCards() {
        Map<String, UserAchievementEntity> earned = new HashMap<>();
        for (UserAchievementEntity a : dao.unlocked()) earned.put(a.tierId, a);
        return cards(dao.definitions(), dao.tiers(), earned, Collections.emptyMap());
    }

    private static List<Card> cards(List<AchievementDefinitionEntity> definitions,
                                    List<AchievementTierEntity> tiers,
                                    Map<String, UserAchievementEntity> earned,
                                    Map<String, Long> progress) {
        List<Card> cards = new ArrayList<>();
        for (AchievementDefinitionEntity d : definitions) {
            List<Level> levels = new ArrayList<>();
            for (AchievementTierEntity tier : tiers) {
                if (!d.id.equals(tier.definitionId)) continue;
                UserAchievementEntity a = earned.get(tier.id);
                levels.add(new Level(tier.name, tier.threshold,
                        a == null ? null : a.unlockedAt, a == null ? null : a.sessionId,
                        a == null ? null : a.sessionDate));
            }
            Long current = progress.get(d.id);
            cards.add(new Card(d.id, d.name, d.description, d.iconKey, d.ruleType,
                    current, Collections.unmodifiableList(levels)));
        }
        return Collections.unmodifiableList(cards);
    }
}
