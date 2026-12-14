package io.github.thiagojosetj.gym.data.sync;

import android.util.Log;

import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.dao.SyncDao;
import io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMeasurementEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.GoalEntity;
import io.github.thiagojosetj.gym.data.local.entity.PersonalRecordEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineAdjustmentEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncConflictEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStateEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStatus;
import io.github.thiagojosetj.gym.data.local.entity.UserAchievementEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserSettingEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutSessionEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutTemplateEntity;
import io.github.thiagojosetj.gym.data.prefs.SecureTokenStore;
import io.github.thiagojosetj.gym.data.prefs.SecureTokenStore.AuthSession;
import io.github.thiagojosetj.gym.data.remote.ApiException;
import io.github.thiagojosetj.gym.data.remote.FlowGymApiClient;
import io.github.thiagojosetj.gym.data.remote.FlowGymApiClient.CatalogResponse;
import io.github.thiagojosetj.gym.data.remote.FlowGymApiClient.PullRecord;
import io.github.thiagojosetj.gym.data.remote.FlowGymApiClient.PullResponse;
import io.github.thiagojosetj.gym.data.remote.FlowGymApiClient.PushResultItem;
import io.github.thiagojosetj.gym.data.seed.CatalogSeeder;
import io.github.thiagojosetj.gym.domain.sync.ConflictStrategy;
import io.github.thiagojosetj.gym.domain.sync.SyncConflictRules;
import io.github.thiagojosetj.gym.domain.sync.SyncEntityType;
import io.github.thiagojosetj.gym.domain.util.IdGenerator;

/**
 * Coordinates offline-first push-before-pull synchronization with the backend (docs/SYNC.md §2–§8).
 *
 * <p>Never blocks UI logging; runs exclusively on background threads / WorkManager workers.
 */
public final class SyncEngine {

    private static final String TAG = "SyncEngine";
    private static final int MAX_BATCH = 500;
    static final int DEFAULT_MAX_PULL_PAGES = 200;

    public enum Outcome {
        SUCCESS,
        OFFLINE_NO_ACCOUNT,
        AUTH_EXPIRED,
        RETRY_TRANSIENT,
        FAILED_PERMANENT
    }

    public static final class SyncResult {
        public final Outcome outcome;
        public final int pushedCount;
        public final int pulledCount;
        public final int conflictCount;
        @Nullable
        public final String message;

        private SyncResult(Outcome outcome, int pushedCount, int pulledCount, int conflictCount,
                           @Nullable String message) {
            this.outcome = outcome;
            this.pushedCount = pushedCount;
            this.pulledCount = pulledCount;
            this.conflictCount = conflictCount;
            this.message = message;
        }

        public static SyncResult success(int pushed, int pulled, int conflicts) {
            return new SyncResult(Outcome.SUCCESS, pushed, pulled, conflicts, null);
        }

        public static SyncResult offline() {
            return new SyncResult(Outcome.OFFLINE_NO_ACCOUNT, 0, 0, 0, null);
        }

        public static SyncResult authExpired() {
            return new SyncResult(Outcome.AUTH_EXPIRED, 0, 0, 0, "Session expired");
        }

        public static SyncResult retry(String message) {
            return new SyncResult(Outcome.RETRY_TRANSIENT, 0, 0, 0, message);
        }

        public static SyncResult permanentFailure(String message) {
            return new SyncResult(Outcome.FAILED_PERMANENT, 0, 0, 0, message);
        }
    }

    private static final class SyncPayloadException extends RuntimeException {
        SyncPayloadException(String message, JSONException cause) {
            super(message, cause);
        }
    }

    private static final class PendingEnvelope {
        final SyncEntityType type;
        final String id;
        @Nullable
        final Long baseVersion;
        final long pushedUpdatedAtMs;
        final boolean deleted;
        final JSONObject payload;

        PendingEnvelope(SyncEntityType type, String id, @Nullable Long baseVersion,
                        long pushedUpdatedAtMs, boolean deleted, JSONObject payload) {
            this.type = type;
            this.id = id;
            this.baseVersion = baseVersion;
            this.pushedUpdatedAtMs = pushedUpdatedAtMs;
            this.deleted = deleted;
            this.payload = payload;
        }
    }

    private final AppDatabase database;
    private final SyncDao syncDao;
    private final SecureTokenStore tokenStore;
    private final FlowGymApiClient apiClient;
    private final CatalogSeeder catalogSeeder;
    private final Clock clock;
    private final IdGenerator ids;
    private final int maxPullPages;
    private final Object syncLock = new Object();

    public SyncEngine(
            AppDatabase database,
            SecureTokenStore tokenStore,
            FlowGymApiClient apiClient,
            CatalogSeeder catalogSeeder,
            Clock clock,
            IdGenerator ids) {
        this(database, tokenStore, apiClient, catalogSeeder, clock, ids, DEFAULT_MAX_PULL_PAGES);
    }

    SyncEngine(
            AppDatabase database,
            SecureTokenStore tokenStore,
            FlowGymApiClient apiClient,
            CatalogSeeder catalogSeeder,
            Clock clock,
            IdGenerator ids,
            int maxPullPages) {
        if (maxPullPages < 1) {
            throw new IllegalArgumentException("maxPullPages must be >= 1");
        }
        this.database = database;
        this.syncDao = database.syncDao();
        this.tokenStore = tokenStore;
        this.apiClient = apiClient;
        this.catalogSeeder = catalogSeeder;
        this.clock = clock;
        this.ids = ids;
        this.maxPullPages = maxPullPages;
    }

    /** Executes one full push-then-pull sync cycle synchronously on a worker thread. */
    @WorkerThread
    public SyncResult syncNow() {
        synchronized (syncLock) {
            AuthSession session = tokenStore.load();
            if (session == null) {
                return SyncResult.offline();
            }
            String currentUserId = database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);
            if (currentUserId == null || !currentUserId.equals(session.userId)) {
                return SyncResult.offline();
            }

            try {
                if (clock.millis() >= session.accessTokenExpiresAtMs) {
                    session = refreshSession(session);
                }

                int totalPushed = 0;
                int totalConflicts = 0;

                // 1. PUSH before PULL (docs/SYNC.md §2), with bounded follow-up rounds for conflict copies
                for (int round = 0; round < 3; round++) {
                    List<PendingEnvelope> pending = collectPendingBatch(currentUserId);
                    if (pending.isEmpty()) {
                        break;
                    }
                    JSONArray changesArray = new JSONArray();
                    for (PendingEnvelope env : pending) {
                        JSONObject item = new JSONObject();
                        item.put("type", env.type.wireName());
                        item.put("id", env.id);
                        if (env.baseVersion != null) {
                            item.put("baseVersion", env.baseVersion);
                        }
                        item.put("updatedAt", Instant.ofEpochMilli(env.pushedUpdatedAtMs).toString());
                        item.put("deleted", env.deleted);
                        item.put("payload", env.payload);
                        changesArray.put(item);
                    }

                    PushCallResult pushCall = pushWithRefresh(session, changesArray);
                    session = pushCall.session;
                    PushApplySummary summary = applyPushResults(currentUserId, session.deviceLabel,
                            pending, pushCall.results);
                    totalPushed += summary.acceptedCount;
                    totalConflicts += summary.conflictCount;

                    if (!summary.createdConflictCopies && pending.size() < MAX_BATCH) {
                        break;
                    }
                }

                // 2. PULL changes using monotonic cursor
                String scope = scopeFor(currentUserId);
                SyncStateEntity state = syncDao.findState(scope);
                long cursor = state == null ? 0L : state.cursor;
                int totalPulled = 0;
                int pullPages = 0;
                boolean resyncRetried = false;

                while (true) {
                    PullCallResult pullCall = pullWithRefresh(session, cursor);
                    session = pullCall.session;
                    PullResponse pull = pullCall.response;

                    if (pull.resyncRequired) {
                        if (SyncConflictRules.requiresFullResync(true, cursor) && !resyncRetried) {
                            cursor = 0L;
                            resyncRetried = true;
                            continue;
                        }
                        Log.w(TAG, "Server repeatedly required full resync; aborting cycle for retry");
                        return SyncResult.retry("Server repeatedly required full resync");
                    }

                    if (pull.fullSnapshot && pull.hasMore) {
                        Log.w(TAG, "Refusing incomplete full snapshot page with hasMore=true");
                        return SyncResult.retry("Incomplete full snapshot page");
                    }

                    if (pull.nextCursor < cursor || (pull.hasMore && pull.nextCursor <= cursor)) {
                        Log.w(TAG, "Pull cursor did not advance: cursor=" + cursor
                                + " nextCursor=" + pull.nextCursor + " hasMore=" + pull.hasMore);
                        return SyncResult.retry("Sync pull cursor did not advance");
                    }

                    int conflictsFromPull = applyPullResponse(currentUserId, session.deviceLabel, scope, pull);
                    totalPulled += pull.changes.size();
                    totalConflicts += conflictsFromPull;
                    cursor = pull.nextCursor;
                    pullPages++;
                    if (!pull.hasMore) {
                        break;
                    }
                    if (pullPages >= maxPullPages) {
                        Log.w(TAG, "Reached maxPullPages=" + maxPullPages + "; pausing pull for next cycle");
                        return SyncResult.retry("Sync pull page limit reached");
                    }
                }

                // 3. Authoritative system catalog check (read-only)
                refreshCatalogIfNewer(session);

                return SyncResult.success(totalPushed, totalPulled, totalConflicts);
            } catch (AuthExpiredException e) {
                tokenStore.clear();
                return SyncResult.authExpired();
            } catch (IOException e) {
                Log.w(TAG, "Transient network error during sync", e);
                return SyncResult.retry(e.getMessage());
            } catch (ApiException e) {
                if (e.isTransient()) {
                    Log.w(TAG, "Transient API error during sync status=" + e.statusCode);
                    return SyncResult.retry(e.getMessage());
                }
                Log.e(TAG, "Permanent API error during sync status=" + e.statusCode);
                return SyncResult.permanentFailure(e.getMessage());
            } catch (JSONException | SyncPayloadException e) {
                Log.e(TAG, "JSON error during sync", e);
                return SyncResult.permanentFailure(e.getMessage());
            }
        }
    }

    public static String scopeFor(String userId) {
        return "user:" + userId;
    }

    // ------------------------------------------------------------------ push helpers

    private List<PendingEnvelope> collectPendingBatch(String ownerUserId) throws JSONException {
        List<PendingEnvelope> batch = new ArrayList<>();

        for (ExerciseEntity e : syncDao.findPendingExercises(ownerUserId)) {
            if (batch.size() >= MAX_BATCH) {
                return batch;
            }
            batch.add(new PendingEnvelope(
                    SyncEntityType.CUSTOM_EXERCISE,
                    e.id,
                    e.serverVersion,
                    e.updatedAt,
                    e.deletedAt != null,
                    SyncAggregateCodec.encodeCustomExercise(syncDao, e)));
        }

        for (WorkoutTemplateEntity t : syncDao.findPendingTemplates(ownerUserId)) {
            if (batch.size() >= MAX_BATCH) {
                return batch;
            }
            batch.add(new PendingEnvelope(
                    SyncEntityType.WORKOUT_TEMPLATE,
                    t.id,
                    t.serverVersion,
                    t.updatedAt,
                    t.deletedAt != null,
                    SyncAggregateCodec.encodeTemplate(syncDao, t)));
        }

        for (RoutineEntity r : syncDao.findPendingRoutines(ownerUserId)) {
            if (batch.size() >= MAX_BATCH) {
                return batch;
            }
            batch.add(new PendingEnvelope(
                    SyncEntityType.ROUTINE,
                    r.id,
                    r.serverVersion,
                    r.updatedAt,
                    r.deletedAt != null,
                    SyncAggregateCodec.encodeRoutine(syncDao, r)));
        }

        for (WorkoutSessionEntity s : syncDao.findPendingSessions(ownerUserId)) {
            if (batch.size() >= MAX_BATCH) {
                return batch;
            }
            batch.add(new PendingEnvelope(
                    SyncEntityType.WORKOUT_SESSION,
                    s.id,
                    s.serverVersion,
                    s.updatedAt,
                    s.deletedAt != null,
                    SyncAggregateCodec.encodeSession(syncDao, s)));
        }

        for (BodyMeasurementEntity bm : syncDao.findPendingBodyMeasurements(ownerUserId)) {
            if (batch.size() >= MAX_BATCH) {
                return batch;
            }
            batch.add(new PendingEnvelope(
                    SyncEntityType.BODY_MEASUREMENT,
                    bm.id,
                    bm.serverVersion,
                    bm.updatedAt,
                    bm.deletedAt != null,
                    SyncAggregateCodec.encodeBodyMeasurement(syncDao, bm)));
        }

        for (GoalEntity g : syncDao.findPendingGoals(ownerUserId)) {
            if (batch.size() >= MAX_BATCH) {
                return batch;
            }
            batch.add(new PendingEnvelope(
                    SyncEntityType.GOAL,
                    g.id,
                    g.serverVersion,
                    g.updatedAt,
                    g.deletedAt != null,
                    SyncAggregateCodec.encodeGoal(g)));
        }

        for (UserSettingEntity us : syncDao.findPendingUserSettings(ownerUserId)) {
            if (batch.size() >= MAX_BATCH) {
                return batch;
            }
            batch.add(new PendingEnvelope(
                    SyncEntityType.USER_SETTING,
                    us.key,
                    null,
                    us.updatedAt,
                    false,
                    SyncAggregateCodec.encodeUserSetting(us)));
        }

        for (RoutineAdjustmentEntity ra : syncDao.findPendingRoutineAdjustments(ownerUserId)) {
            if (batch.size() >= MAX_BATCH) {
                return batch;
            }
            batch.add(new PendingEnvelope(
                    SyncEntityType.ROUTINE_ADJUSTMENT,
                    ra.id,
                    null,
                    ra.createdAt,
                    false,
                    SyncAggregateCodec.encodeRoutineAdjustment(ra)));
        }

        for (PersonalRecordEntity pr : syncDao.findPendingPersonalRecords(ownerUserId)) {
            if (batch.size() >= MAX_BATCH) {
                return batch;
            }
            batch.add(new PendingEnvelope(
                    SyncEntityType.PERSONAL_RECORD,
                    pr.id,
                    null,
                    pr.achievedAt,
                    false,
                    SyncAggregateCodec.encodePersonalRecord(pr)));
        }

        for (UserAchievementEntity ua : syncDao.findPendingUserAchievements(ownerUserId)) {
            if (batch.size() >= MAX_BATCH) {
                return batch;
            }
            batch.add(new PendingEnvelope(
                    SyncEntityType.USER_ACHIEVEMENT,
                    ua.id,
                    null,
                    ua.unlockedAt,
                    false,
                    SyncAggregateCodec.encodeUserAchievement(ua)));
        }

        return batch;
    }

    private PushApplySummary applyPushResults(
            String ownerUserId,
            String deviceLabel,
            List<PendingEnvelope> sent,
            List<PushResultItem> results) {
        int[] counts = new int[2]; // [0]=accepted, [1]=conflicts
        boolean[] createdCopies = new boolean[1];
        long now = clock.millis();

        database.runInTransaction(() -> {
            int count = Math.min(sent.size(), results.size());
            for (int i = 0; i < count; i++) {
                PendingEnvelope env = sent.get(i);
                PushResultItem res = results.get(i);
                if ("ACCEPTED".equals(res.status)) {
                    markAccepted(ownerUserId, env, res.serverVersion);
                    counts[0]++;
                } else if ("ACCEPTED_WITH_CONFLICT_WARNING".equals(res.status)) {
                    markAccepted(ownerUserId, env, res.serverVersion);
                    recordConflict(ownerUserId, env.type, env.id, ConflictStrategy.LWW_WITH_WARNING,
                            env.payload.toString(), res.serverVersion,
                            "Medição corporal atualizada com aviso de edição simultânea.", now);
                    counts[1]++;
                } else if ("CONFLICT".equals(res.status)) {
                    resolveConflict(ownerUserId, deviceLabel, env.type, env.id,
                            env.payload.toString(), res.serverVersion, res.serverRecord, now);
                    if (SyncConflictRules.strategyFor(env.type) == ConflictStrategy.CONFLICT_COPY) {
                        createdCopies[0] = true;
                    }
                    counts[1]++;
                }
            }
        });
        return new PushApplySummary(counts[0], counts[1], createdCopies[0]);
    }

    private void markAccepted(String ownerUserId, PendingEnvelope env, long serverVersion) {
        switch (env.type) {
            case CUSTOM_EXERCISE:
                if (syncDao.markExerciseSyncedIfUnchanged(
                        env.id, ownerUserId, env.pushedUpdatedAtMs, serverVersion) == 0) {
                    syncDao.updateExerciseServerVersionIfChanged(
                            env.id, ownerUserId, env.pushedUpdatedAtMs, serverVersion);
                }
                break;
            case WORKOUT_TEMPLATE:
                if (syncDao.markTemplateSyncedIfUnchanged(
                        env.id, ownerUserId, env.pushedUpdatedAtMs, serverVersion) == 0) {
                    syncDao.updateTemplateServerVersionIfChanged(
                            env.id, ownerUserId, env.pushedUpdatedAtMs, serverVersion);
                }
                break;
            case WORKOUT_SESSION:
                if (syncDao.markSessionSyncedIfUnchanged(
                        env.id, ownerUserId, env.pushedUpdatedAtMs, serverVersion) == 0) {
                    syncDao.updateSessionServerVersionIfChanged(
                            env.id, ownerUserId, env.pushedUpdatedAtMs, serverVersion);
                }
                break;
            case ROUTINE:
                if (syncDao.markRoutineSyncedIfUnchanged(
                        env.id, ownerUserId, env.pushedUpdatedAtMs, serverVersion) == 0) {
                    syncDao.updateRoutineServerVersionIfChanged(
                            env.id, ownerUserId, env.pushedUpdatedAtMs, serverVersion);
                }
                break;
            case BODY_MEASUREMENT:
                if (syncDao.markBodyMeasurementSyncedIfUnchanged(
                        env.id, ownerUserId, env.pushedUpdatedAtMs, serverVersion) == 0) {
                    syncDao.updateBodyMeasurementServerVersionIfChanged(
                            env.id, ownerUserId, env.pushedUpdatedAtMs, serverVersion);
                }
                break;
            case GOAL:
                if (syncDao.markGoalSyncedIfUnchanged(
                        env.id, ownerUserId, env.pushedUpdatedAtMs, serverVersion) == 0) {
                    syncDao.updateGoalServerVersionIfChanged(
                            env.id, ownerUserId, env.pushedUpdatedAtMs, serverVersion);
                }
                break;
            case USER_SETTING:
                syncDao.markUserSettingSyncedIfUnchanged(ownerUserId, env.id, env.pushedUpdatedAtMs);
                break;
            case ROUTINE_ADJUSTMENT:
                syncDao.markRoutineAdjustmentSynced(env.id);
                break;
            case PERSONAL_RECORD:
                syncDao.markPersonalRecordSynced(env.id, ownerUserId);
                break;
            case USER_ACHIEVEMENT:
                syncDao.markUserAchievementSynced(env.id, ownerUserId);
                break;
        }
    }

    // ------------------------------------------------------------------ pull helpers

    private int applyPullResponse(
            String ownerUserId,
            String deviceLabel,
            String scope,
            PullResponse pull) {
        int[] conflicts = new int[1];
        long now = clock.millis();
        List<PullRecord> ordered = new ArrayList<>(pull.changes);
        ordered.sort(Comparator.comparingInt(r -> applyOrder(SyncEntityType.fromWireName(r.type))));

        database.runInTransaction(() -> {
            Set<String> snapshotKeys = new HashSet<>();
            for (PullRecord rec : ordered) {
                SyncEntityType type = SyncEntityType.fromWireName(rec.type);
                snapshotKeys.add(key(type, rec.id));
                long serverUpdatedMs = rec.updatedAt.toEpochMilli();
                try {
                    boolean conflicted = applyPulledRecord(
                            ownerUserId, deviceLabel, type, rec, serverUpdatedMs, now);
                    if (conflicted) {
                        conflicts[0]++;
                    }
                } catch (JSONException e) {
                    throw new SyncPayloadException("Invalid server payload for " + rec.type + ":" + rec.id, e);
                }
            }

            if (pull.fullSnapshot) {
                reconcileSnapshotDeletions(ownerUserId, snapshotKeys);
            }

            SyncStateEntity nextState = new SyncStateEntity();
            nextState.scope = scope;
            nextState.cursor = pull.nextCursor;
            nextState.lastSuccessAt = now;
            nextState.updatedAt = now;
            syncDao.upsertState(nextState);
        });
        return conflicts[0];
    }

    private boolean applyPulledRecord(
            String ownerUserId,
            String deviceLabel,
            SyncEntityType type,
            PullRecord rec,
            long serverUpdatedMs,
            long now) throws JSONException {
        if (type.isAppendOnly()) {
            switch (type) {
                case ROUTINE_ADJUSTMENT:
                    SyncAggregateCodec.applyRoutineAdjustmentFromServer(syncDao, ownerUserId, rec.id, rec.payload);
                    break;
                case PERSONAL_RECORD:
                    SyncAggregateCodec.applyPersonalRecordFromServer(syncDao, ownerUserId, rec.id, rec.payload);
                    break;
                case USER_ACHIEVEMENT:
                    SyncAggregateCodec.applyUserAchievementFromServer(syncDao, ownerUserId, rec.id, rec.payload);
                    break;
                default:
                    break;
            }
            return false;
        }

        if (type == SyncEntityType.USER_SETTING) {
            SyncAggregateCodec.applyUserSettingFromServer(
                    syncDao, ownerUserId, rec.id, serverUpdatedMs, rec.deleted, rec.payload);
            return false;
        }

        if (isLocalPending(ownerUserId, type, rec.id)) {
            String localJson = encodeLocalJson(ownerUserId, type, rec.id);
            resolveConflict(ownerUserId, deviceLabel, type, rec.id, localJson,
                    rec.serverVersion, rec, now);
            return true;
        }

        applyCanonicalFromServer(ownerUserId, type, rec.id, rec.serverVersion,
                serverUpdatedMs, rec.deleted, rec.payload);
        return false;
    }

    private void resolveConflict(
            String ownerUserId,
            String deviceLabel,
            SyncEntityType type,
            String id,
            @Nullable String localPayloadJson,
            long serverVersion,
            @Nullable PullRecord serverRecord,
            long now) {
        ConflictStrategy strategy = SyncConflictRules.strategyFor(type);
        long serverUpdatedMs = serverRecord == null ? now : serverRecord.updatedAt.toEpochMilli();
        boolean serverDeleted = serverRecord == null || serverRecord.deleted;
        JSONObject serverPayload = serverRecord == null ? null : serverRecord.payload;

        try {
            switch (strategy) {
                case CONFLICT_COPY:
                    String copyName = createConflictCopy(ownerUserId, type, id, deviceLabel, now);
                    if (serverRecord == null) {
                        hardDeleteAggregate(ownerUserId, type, id);
                    } else {
                        applyCanonicalFromServer(ownerUserId, type, id, serverVersion,
                                serverUpdatedMs, serverDeleted, serverPayload);
                    }
                    String summary = copyName != null
                            ? "Conflito resolvido sem perda: cópia criada como \"" + copyName + "\"."
                            : "Conflito resolvido mantendo a versão do servidor.";
                    recordConflict(ownerUserId, type, id, strategy, localPayloadJson,
                            serverVersion, summary, now);
                    break;
                case SERVER_WINS_ARCHIVE_LOCAL:
                    if (serverRecord == null) {
                        hardDeleteAggregate(ownerUserId, type, id);
                    } else {
                        applyCanonicalFromServer(ownerUserId, type, id, serverVersion,
                                serverUpdatedMs, serverDeleted, serverPayload);
                    }
                    recordConflict(ownerUserId, type, id, strategy, localPayloadJson, serverVersion,
                            "Conflito em registro: versão do servidor aplicada; cópia local preservada aqui.",
                            now);
                    break;
                case LWW_WITH_WARNING:
                    if (serverRecord == null) {
                        hardDeleteAggregate(ownerUserId, type, id);
                    } else {
                        applyCanonicalFromServer(ownerUserId, type, id, serverVersion,
                                serverUpdatedMs, serverDeleted, serverPayload);
                    }
                    recordConflict(ownerUserId, type, id, strategy, localPayloadJson, serverVersion,
                            "Medição corporal substituída pela versão mais recente do servidor.",
                            now);
                    break;
                case LWW_SILENT:
                case APPEND_ONLY_UNION:
                    applyCanonicalFromServer(ownerUserId, type, id, serverVersion,
                            serverUpdatedMs, serverDeleted, serverPayload);
                    break;
            }
        } catch (JSONException e) {
            throw new SyncPayloadException("Failed to resolve sync conflict for " + type + ":" + id, e);
        }
    }

    @Nullable
    private String createConflictCopy(
            String ownerUserId,
            SyncEntityType type,
            String id,
            String deviceLabel,
            long now) {
        switch (type) {
            case WORKOUT_TEMPLATE: {
                WorkoutTemplateEntity tpl = syncDao.findTemplateAny(id, ownerUserId);
                return tpl == null ? null
                        : SyncAggregateCodec.cloneTemplateConflictCopy(syncDao, tpl, deviceLabel, now, ids);
            }
            case CUSTOM_EXERCISE: {
                ExerciseEntity ex = syncDao.findExerciseAny(id);
                return (ex == null || !ownerUserId.equals(ex.ownerUserId)) ? null
                        : SyncAggregateCodec.cloneCustomExerciseConflictCopy(syncDao, ex, deviceLabel, now, ids);
            }
            case ROUTINE: {
                RoutineEntity r = syncDao.findRoutineAny(id, ownerUserId);
                return r == null ? null
                        : SyncAggregateCodec.cloneRoutineConflictCopy(syncDao, r, deviceLabel, now, ids);
            }
            default:
                return null;
        }
    }

    private void applyCanonicalFromServer(
            String ownerUserId,
            SyncEntityType type,
            String id,
            long serverVersion,
            long serverUpdatedMs,
            boolean deleted,
            @Nullable JSONObject payload) throws JSONException {
        switch (type) {
            case WORKOUT_TEMPLATE:
                SyncAggregateCodec.applyTemplateFromServer(
                        syncDao, ownerUserId, id, serverVersion, serverUpdatedMs, deleted, payload);
                break;
            case WORKOUT_SESSION:
                SyncAggregateCodec.applySessionFromServer(
                        syncDao, ownerUserId, id, serverVersion, serverUpdatedMs, deleted, payload);
                break;
            case CUSTOM_EXERCISE:
                SyncAggregateCodec.applyCustomExerciseFromServer(
                        syncDao, ownerUserId, id, serverVersion, serverUpdatedMs, deleted, payload);
                break;
            case ROUTINE:
                SyncAggregateCodec.applyRoutineFromServer(
                        syncDao, ownerUserId, id, serverVersion, serverUpdatedMs, deleted, payload);
                break;
            case BODY_MEASUREMENT:
                SyncAggregateCodec.applyBodyMeasurementFromServer(
                        syncDao, ownerUserId, id, serverVersion, serverUpdatedMs, deleted, payload);
                break;
            case GOAL:
                SyncAggregateCodec.applyGoalFromServer(
                        syncDao, ownerUserId, id, serverVersion, serverUpdatedMs, deleted, payload);
                break;
            case USER_SETTING:
                SyncAggregateCodec.applyUserSettingFromServer(
                        syncDao, ownerUserId, id, serverUpdatedMs, deleted, payload);
                break;
            default:
                break;
        }
    }

    private boolean isLocalPending(String ownerUserId, SyncEntityType type, String id) {
        switch (type) {
            case WORKOUT_TEMPLATE: {
                WorkoutTemplateEntity e = syncDao.findTemplateAny(id, ownerUserId);
                return e != null && e.syncStatus == SyncStatus.PENDING;
            }
            case WORKOUT_SESSION: {
                WorkoutSessionEntity e = syncDao.findSessionAny(id, ownerUserId);
                return e != null && e.syncStatus == SyncStatus.PENDING;
            }
            case CUSTOM_EXERCISE: {
                ExerciseEntity e = syncDao.findExerciseAny(id);
                return e != null && ownerUserId.equals(e.ownerUserId) && e.syncStatus == SyncStatus.PENDING;
            }
            case ROUTINE: {
                RoutineEntity e = syncDao.findRoutineAny(id, ownerUserId);
                return e != null && e.syncStatus == SyncStatus.PENDING;
            }
            case BODY_MEASUREMENT: {
                BodyMeasurementEntity e = syncDao.findBodyMeasurementAny(id, ownerUserId);
                return e != null && e.syncStatus == SyncStatus.PENDING;
            }
            case GOAL: {
                GoalEntity e = syncDao.findGoalAny(id, ownerUserId);
                return e != null && e.syncStatus == SyncStatus.PENDING;
            }
            default:
                return false;
        }
    }

    @Nullable
    private String encodeLocalJson(String ownerUserId, SyncEntityType type, String id) throws JSONException {
        switch (type) {
            case WORKOUT_TEMPLATE: {
                WorkoutTemplateEntity e = syncDao.findTemplateAny(id, ownerUserId);
                return e == null ? null : SyncAggregateCodec.encodeTemplate(syncDao, e).toString();
            }
            case WORKOUT_SESSION: {
                WorkoutSessionEntity e = syncDao.findSessionAny(id, ownerUserId);
                return e == null ? null : SyncAggregateCodec.encodeSession(syncDao, e).toString();
            }
            case CUSTOM_EXERCISE: {
                ExerciseEntity e = syncDao.findExerciseAny(id);
                return e == null ? null : SyncAggregateCodec.encodeCustomExercise(syncDao, e).toString();
            }
            case ROUTINE: {
                RoutineEntity e = syncDao.findRoutineAny(id, ownerUserId);
                return e == null ? null : SyncAggregateCodec.encodeRoutine(syncDao, e).toString();
            }
            case BODY_MEASUREMENT: {
                BodyMeasurementEntity e = syncDao.findBodyMeasurementAny(id, ownerUserId);
                return e == null ? null : SyncAggregateCodec.encodeBodyMeasurement(syncDao, e).toString();
            }
            case GOAL: {
                GoalEntity e = syncDao.findGoalAny(id, ownerUserId);
                return e == null ? null : SyncAggregateCodec.encodeGoal(e).toString();
            }
            default:
                return null;
        }
    }

    private void reconcileSnapshotDeletions(String ownerUserId, Set<String> snapshotKeys) {
        for (WorkoutTemplateEntity t : syncDao.findAllTemplates(ownerUserId)) {
            if (t.syncStatus == SyncStatus.SYNCED
                    && !snapshotKeys.contains(key(SyncEntityType.WORKOUT_TEMPLATE, t.id))) {
                syncDao.hardDeleteTemplate(t.id, ownerUserId);
            }
        }
        for (WorkoutSessionEntity s : syncDao.findAllFinishedSessions(ownerUserId)) {
            if (s.syncStatus == SyncStatus.SYNCED
                    && !snapshotKeys.contains(key(SyncEntityType.WORKOUT_SESSION, s.id))) {
                syncDao.hardDeleteSession(s.id, ownerUserId);
            }
        }
        for (RoutineEntity r : syncDao.findAllRoutines(ownerUserId)) {
            if (r.syncStatus == SyncStatus.SYNCED
                    && !snapshotKeys.contains(key(SyncEntityType.ROUTINE, r.id))) {
                syncDao.hardDeleteRoutine(r.id, ownerUserId);
            }
        }
        for (BodyMeasurementEntity bm : syncDao.findAllBodyMeasurements(ownerUserId)) {
            if (bm.syncStatus == SyncStatus.SYNCED
                    && !snapshotKeys.contains(key(SyncEntityType.BODY_MEASUREMENT, bm.id))) {
                syncDao.hardDeleteBodyMeasurement(bm.id, ownerUserId);
            }
        }
        for (GoalEntity g : syncDao.findAllGoals(ownerUserId)) {
            if (g.syncStatus == SyncStatus.SYNCED
                    && !snapshotKeys.contains(key(SyncEntityType.GOAL, g.id))) {
                syncDao.hardDeleteGoal(g.id, ownerUserId);
            }
        }
        for (UserSettingEntity us : syncDao.findAllUserSettings(ownerUserId)) {
            if (us.syncStatus == SyncStatus.SYNCED
                    && !snapshotKeys.contains(key(SyncEntityType.USER_SETTING, us.key))) {
                syncDao.hardDeleteUserSetting(ownerUserId, us.key);
            }
        }
        for (ExerciseEntity e : syncDao.findAllCustomExercises(ownerUserId)) {
            if (e.syncStatus == SyncStatus.SYNCED
                    && !snapshotKeys.contains(key(SyncEntityType.CUSTOM_EXERCISE, e.id))) {
                syncDao.hardDeleteCustomExercise(e.id, ownerUserId);
            }
        }
    }

    private void hardDeleteAggregate(String ownerUserId, SyncEntityType type, String id) {
        switch (type) {
            case WORKOUT_TEMPLATE:
                syncDao.hardDeleteTemplate(id, ownerUserId);
                break;
            case WORKOUT_SESSION:
                syncDao.hardDeleteSession(id, ownerUserId);
                break;
            case CUSTOM_EXERCISE:
                syncDao.hardDeleteCustomExercise(id, ownerUserId);
                break;
            case ROUTINE:
                syncDao.hardDeleteRoutine(id, ownerUserId);
                break;
            case BODY_MEASUREMENT:
                syncDao.hardDeleteBodyMeasurement(id, ownerUserId);
                break;
            case GOAL:
                syncDao.hardDeleteGoal(id, ownerUserId);
                break;
            case USER_SETTING:
                syncDao.hardDeleteUserSetting(ownerUserId, id);
                break;
            default:
                break;
        }
    }

    private void recordConflict(
            String ownerUserId,
            SyncEntityType type,
            String entityId,
            ConflictStrategy strategy,
            @Nullable String localPayload,
            long serverVersion,
            String summary,
            long now) {
        SyncConflictEntity conflict = new SyncConflictEntity();
        conflict.id = ids.newId();
        conflict.ownerUserId = ownerUserId;
        conflict.entityType = type.wireName();
        conflict.entityId = entityId;
        conflict.strategy = strategy.name();
        conflict.localPayload = localPayload;
        conflict.serverVersion = serverVersion;
        conflict.summary = summary;
        conflict.createdAt = now;
        conflict.resolvedAt = null;
        syncDao.insertConflict(conflict);
    }

    // ------------------------------------------------------------------ auth & catalog

    private PushCallResult pushWithRefresh(AuthSession session, JSONArray changes)
            throws IOException, ApiException, AuthExpiredException {
        try {
            return new PushCallResult(session, apiClient.push(session.serverBaseUrl, session.accessToken, changes));
        } catch (ApiException e) {
            if (!e.isUnauthorized()) {
                throw e;
            }
            AuthSession refreshed = refreshSession(session);
            return new PushCallResult(refreshed,
                    apiClient.push(refreshed.serverBaseUrl, refreshed.accessToken, changes));
        }
    }

    private PullCallResult pullWithRefresh(AuthSession session, long cursor)
            throws IOException, ApiException, AuthExpiredException {
        try {
            return new PullCallResult(session,
                    apiClient.pull(session.serverBaseUrl, session.accessToken, cursor, MAX_BATCH));
        } catch (ApiException e) {
            if (!e.isUnauthorized()) {
                throw e;
            }
            AuthSession refreshed = refreshSession(session);
            return new PullCallResult(refreshed,
                    apiClient.pull(refreshed.serverBaseUrl, refreshed.accessToken, cursor, MAX_BATCH));
        }
    }

    private AuthSession refreshSession(AuthSession current) throws IOException, AuthExpiredException {
        try {
            FlowGymApiClient.AuthPayload refreshed = apiClient.refresh(
                    current.serverBaseUrl, current.refreshToken, current.deviceLabel);
            AuthSession updated = current.withTokens(
                    refreshed.accessToken, refreshed.refreshToken, refreshed.expiresAtMs);
            tokenStore.save(updated);
            return updated;
        } catch (ApiException e) {
            if (e.isUnauthorized() || e.statusCode == 400 || e.statusCode == 403) {
                throw new AuthExpiredException(e);
            }
            throw new IOException("Token refresh failed with status " + e.statusCode, e);
        }
    }

    private void refreshCatalogIfNewer(AuthSession session) {
        try {
            String stored = database.metadataDao().get(AppMetadataEntity.KEY_CATALOG_VERSION);
            int currentVersion = CatalogSeeder.parseStoredVersion(stored);
            CatalogResponse response = apiClient.fetchCatalog(session.serverBaseUrl, currentVersion);
            if (!response.upToDate && response.catalog != null) {
                catalogSeeder.applyRemoteCatalog(response.catalog.toString());
            }
        } catch (Exception e) {
            // Catalog refresh is opportunistic; training data sync already succeeded.
            Log.w(TAG, "Catalog check skipped due to error", e);
        }
    }

    private static int applyOrder(SyncEntityType type) {
        switch (type) {
            case CUSTOM_EXERCISE:
                return 0;
            case WORKOUT_TEMPLATE:
                return 1;
            case ROUTINE:
                return 2;
            case WORKOUT_SESSION:
                return 3;
            case BODY_MEASUREMENT:
                return 4;
            case GOAL:
                return 5;
            case USER_SETTING:
                return 6;
            case ROUTINE_ADJUSTMENT:
                return 7;
            case PERSONAL_RECORD:
                return 8;
            case USER_ACHIEVEMENT:
                return 9;
            default:
                return 10;
        }
    }

    private static String key(SyncEntityType type, String id) {
        return type.wireName() + ":" + id;
    }

    private static final class PushCallResult {
        final AuthSession session;
        final List<PushResultItem> results;

        PushCallResult(AuthSession session, List<PushResultItem> results) {
            this.session = session;
            this.results = results;
        }
    }

    private static final class PullCallResult {
        final AuthSession session;
        final PullResponse response;

        PullCallResult(AuthSession session, PullResponse response) {
            this.session = session;
            this.response = response;
        }
    }

    private static final class PushApplySummary {
        final int acceptedCount;
        final int conflictCount;
        final boolean createdConflictCopies;

        PushApplySummary(int acceptedCount, int conflictCount, boolean createdConflictCopies) {
            this.acceptedCount = acceptedCount;
            this.conflictCount = conflictCount;
            this.createdConflictCopies = createdConflictCopies;
        }
    }

    private static final class AuthExpiredException extends Exception {
        AuthExpiredException(Throwable cause) {
            super(cause);
        }
    }
}
