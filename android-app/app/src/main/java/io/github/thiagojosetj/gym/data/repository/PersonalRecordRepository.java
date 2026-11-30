package io.github.thiagojosetj.gym.data.repository;

import androidx.annotation.WorkerThread;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.dao.MetadataDao;
import io.github.thiagojosetj.gym.data.local.dao.PersonalRecordDao;
import io.github.thiagojosetj.gym.data.local.dao.SessionDao;
import io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity;
import io.github.thiagojosetj.gym.data.local.entity.PersonalRecordEntity;
import io.github.thiagojosetj.gym.data.local.row.ExerciseAppearanceRow;
import io.github.thiagojosetj.gym.data.local.row.PersonalRecordRow;
import io.github.thiagojosetj.gym.domain.progress.ExerciseAppearance;
import io.github.thiagojosetj.gym.domain.progress.PersonalRecordEntry;
import io.github.thiagojosetj.gym.domain.progress.PersonalRecordHistory;
import io.github.thiagojosetj.gym.domain.session.SessionExercise;
import io.github.thiagojosetj.gym.domain.util.IdGenerator;

/**
 * Derived personal-record milestones persisted in {@code personal_record} (PRODUCT_SPEC §10).
 *
 * <p>Rows are appended when a workout is finalized, and recalculated per exercise whenever a
 * finished session is soft-deleted from history so derived PRs never drift from the session
 * snapshots they came from.
 */
public final class PersonalRecordRepository {

    public static final String META_PR_HISTORY_VERSION = "pr_history_version";
    public static final String CURRENT_PR_HISTORY_VERSION = "1";

    private final AppDatabase database;
    private final PersonalRecordDao prDao;
    private final SessionDao sessionDao;
    private final MetadataDao metadataDao;
    private final UserRepository users;
    private final AppExecutors executors;
    private final IdGenerator ids;

    public PersonalRecordRepository(AppDatabase database, UserRepository users,
                                    AppExecutors executors, IdGenerator ids) {
        this.database = database;
        this.prDao = database.personalRecordDao();
        this.sessionDao = database.sessionDao();
        this.metadataDao = database.metadataDao();
        this.users = users;
        this.executors = executors;
        this.ids = ids;
    }

    /**
     * Backfills {@code personal_record} once after upgrading from pre-v6 databases so existing
     * completed sessions have their chronological PR history ready on first launch.
     */
    @WorkerThread
    public void ensureBackfilled() {
        database.runInTransaction(() -> {
            if (CURRENT_PR_HISTORY_VERSION.equals(metadataDao.get(META_PR_HISTORY_VERSION))) {
                return;
            }
            recalculateAllSync(users.requireCurrentUserId());
            metadataDao.put(new AppMetadataEntity(
                    META_PR_HISTORY_VERSION, CURRENT_PR_HISTORY_VERSION));
        });
    }

    /**
     * Rebuilds the entire {@code personal_record} history for the current user from completed,
     * non-deleted sessions.
     */
    public void recalculateAll(Runnable onDone, Consumer<Throwable> onError) {
        executors.runOnDisk(() -> {
            database.runInTransaction(() -> {
                recalculateAllSync(users.requireCurrentUserId());
                metadataDao.put(new AppMetadataEntity(
                        META_PR_HISTORY_VERSION, CURRENT_PR_HISTORY_VERSION));
            });
            return null;
        }, ignored -> onDone.run(), onError);
    }

    public void loadByExercise(String exerciseId, Consumer<List<PersonalRecordEntry>> onResult,
                               Consumer<Throwable> onError) {
        executors.runOnDisk(() -> findHistoryByExerciseSync(exerciseId), onResult, onError);
    }

    public void loadAchievedBySession(String sessionId, Consumer<List<PersonalRecordEntry>> onResult,
                                      Consumer<Throwable> onError) {
        executors.runOnDisk(() -> findAchievedBySessionSync(sessionId), onResult, onError);
    }

    // ------------------------------------------------------------------ package-private sync hooks

    /**
     * Evaluates and persists every new PR milestone (including baselines) reached in
     * {@code sessionId}. Must run inside the same transaction as finishing the session.
     */
    List<PersonalRecordEntry> recordForFinishedSessionSync(String ownerUserId, String sessionId) {
        List<String> exerciseIds = prDao.findDistinctExerciseIdsInSession(sessionId);
        for (String exerciseId : exerciseIds) {
            if (prDao.countBySessionAndExercise(ownerUserId, sessionId, exerciseId) > 0) {
                continue;
            }
            List<PersonalRecordEntry> derived = PersonalRecordHistory.of(
                    loadAppearances(sessionDao, exerciseId));
            boolean hasExisting = prDao.countByExercise(ownerUserId, exerciseId) > 0;
            List<PersonalRecordEntity> toInsert = new ArrayList<>();
            for (PersonalRecordEntry entry : derived) {
                // If an exercise already has stored PR rows, append only the new milestones from
                // this session so existing row UUIDs stay untouched. If it has none yet (including
                // pre-v6 sessions not yet backfilled), insert the whole timeline once.
                if (!hasExisting || sessionId.equals(entry.sessionId())) {
                    toInsert.add(toEntity(ownerUserId, entry));
                }
            }
            if (!toInsert.isEmpty()) {
                prDao.insertAll(toInsert);
            }
        }
        return findAllBySessionSync(sessionId);
    }

    void recalculateForCurrentUserExercisesSync(List<String> exerciseIds) {
        recalculateForExercisesSync(users.requireCurrentUserId(), exerciseIds);
    }

    void recalculateForExercisesSync(String ownerUserId, List<String> exerciseIds) {
        if (exerciseIds == null || exerciseIds.isEmpty()) {
            return;
        }
        for (String exerciseId : exerciseIds) {
            prDao.deleteByExercise(ownerUserId, exerciseId);
            List<PersonalRecordEntry> derived = PersonalRecordHistory.of(
                    loadAppearances(sessionDao, exerciseId));
            if (!derived.isEmpty()) {
                prDao.insertAll(toEntities(ownerUserId, derived));
            }
        }
    }

    List<PersonalRecordEntry> findAchievedBySessionSync(String sessionId) {
        return toEntries(prDao.findAchievedBySession(sessionId));
    }

    List<PersonalRecordEntry> findAllBySessionSync(String sessionId) {
        return toEntries(prDao.findAllBySession(sessionId));
    }

    List<PersonalRecordEntry> findHistoryByExerciseSync(String exerciseId) {
        return toEntries(prDao.findByExercise(exerciseId));
    }

    /**
     * Loads all completed appearances of one exercise, oldest-first, using each session's own
     * snapshot. Shared with {@link ProgressRepository} so PR derivation and charts read the exact
     * same appearance timeline.
     */
    static List<ExerciseAppearance> loadAppearances(SessionDao sessionDao, String exerciseId) {
        List<ExerciseAppearanceRow> rows = sessionDao.findAppearancesOfExercise(exerciseId);
        if (rows.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, ExerciseAppearanceRow> bySessionExercise = new HashMap<>();
        for (ExerciseAppearanceRow row : rows) {
            bySessionExercise.put(row.sessionExerciseId, row);
        }
        List<ExerciseAppearance> appearances = new ArrayList<>(rows.size());
        // Mapped by the same code the active screen uses, so a drop-set is nested into its set
        // here exactly as it is there - and counted once, as ADR-0037 requires.
        for (SessionExercise exercise : SessionMapper.toExercises(
                sessionDao.findSetsOfExercise(exerciseId), null)) {
            ExerciseAppearanceRow row = bySessionExercise.get(exercise.id());
            if (row == null) {
                continue;
            }
            appearances.add(new ExerciseAppearance(row.sessionId, row.localDate,
                    row.startedAt, row.endedAt, exercise));
        }
        return appearances;
    }

    // ------------------------------------------------------------------ internals

    private void recalculateAllSync(String ownerUserId) {
        prDao.deleteAllForUser(ownerUserId);
        recalculateForExercisesSync(ownerUserId, prDao.findAllCompletedExerciseIds(ownerUserId));
    }

    private List<PersonalRecordEntity> toEntities(String ownerUserId,
                                                  List<PersonalRecordEntry> entries) {
        List<PersonalRecordEntity> entities = new ArrayList<>(entries.size());
        for (PersonalRecordEntry entry : entries) {
            entities.add(toEntity(ownerUserId, entry));
        }
        return entities;
    }

    private PersonalRecordEntity toEntity(String ownerUserId, PersonalRecordEntry entry) {
        PersonalRecordEntity entity = new PersonalRecordEntity();
        entity.id = ids.newId();
        entity.ownerUserId = ownerUserId;
        entity.exerciseId = entry.exerciseId();
        entity.recordType = entry.recordType();
        entity.value = entry.value();
        entity.weightGrams = entry.weightGrams();
        entity.reps = entry.reps();
        entity.loadBasis = entry.loadBasis();
        entity.sessionId = entry.sessionId();
        entity.setLogId = entry.setLogId();
        entity.achievedAt = entry.achievedAt();
        entity.isBaseline = entry.isBaseline();
        return entity;
    }

    private static List<PersonalRecordEntry> toEntries(List<PersonalRecordRow> rows) {
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyList();
        }
        List<PersonalRecordEntry> entries = new ArrayList<>(rows.size());
        for (PersonalRecordRow row : rows) {
            entries.add(new PersonalRecordEntry(
                    row.id,
                    row.exerciseId,
                    row.exerciseName,
                    row.recordType,
                    row.value,
                    row.weightGrams,
                    row.reps,
                    row.loadBasis,
                    row.sessionId,
                    row.setLogId,
                    row.localDate,
                    row.achievedAt,
                    row.isBaseline));
        }
        return Collections.unmodifiableList(entries);
    }
}
