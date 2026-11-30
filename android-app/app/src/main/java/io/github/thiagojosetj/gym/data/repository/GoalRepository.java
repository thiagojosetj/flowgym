package io.github.thiagojosetj.gym.data.repository;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Transformations;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Objects;
import java.util.function.Consumer;

import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.dao.GoalDao;
import io.github.thiagojosetj.gym.data.local.entity.GoalEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStatus;
import io.github.thiagojosetj.gym.domain.routine.GoalKind;
import io.github.thiagojosetj.gym.domain.routine.WeeklyGoal;
import io.github.thiagojosetj.gym.domain.util.IdGenerator;

/**
 * Concrete repository for weekly training goals (ROU-05, ADR-0017).
 */
public final class GoalRepository {

    private final AppDatabase database;
    private final GoalDao dao;
    private final UserRepository users;
    private final AppExecutors executors;
    private final Clock clock;
    private final IdGenerator ids;

    public GoalRepository(AppDatabase database, UserRepository users,
                          AppExecutors executors, Clock clock, IdGenerator ids) {
        this.database = database;
        this.dao = database.goalDao();
        this.users = users;
        this.executors = executors;
        this.clock = clock;
        this.ids = ids;
    }

    public LiveData<WeeklyGoal> observeActiveWeeklyGoal() {
        return Transformations.map(dao.observeActiveByKind(GoalKind.SESSIONS_PER_WEEK),
                RoutineMapper::toWeeklyGoal);
    }

    public void loadActiveWeeklyGoal(Consumer<WeeklyGoal> onResult, Consumer<Throwable> onError) {
        executors.runOnDisk(() -> RoutineMapper.toWeeklyGoal(
                dao.findActiveByKind(GoalKind.SESSIONS_PER_WEEK)), onResult, onError);
    }

    /**
     * Saves a new active weekly goal, deactivating any earlier weekly goal in the same
     * transaction so at most one {@code SESSIONS_PER_WEEK} goal is active per user.
     */
    public void saveWeeklyGoal(int targetSessionsPerWeek, LocalDate startsOn,
                               @Nullable LocalDate endsOn,
                               Consumer<String> onSaved, Consumer<Throwable> onError) {
        Objects.requireNonNull(startsOn, "startsOn is required");
        executors.runOnDisk(() -> {
            String goalId = ids.newId();
            WeeklyGoal validated = new WeeklyGoal(goalId, targetSessionsPerWeek, startsOn, endsOn);
            long now = clock.millis();
            String ownerId = users.requireCurrentUserId();
            database.runInTransaction(() -> {
                dao.deactivateActiveByKind(ownerId, GoalKind.SESSIONS_PER_WEEK, now);
                GoalEntity entity = new GoalEntity();
                entity.id = validated.id();
                entity.ownerUserId = ownerId;
                entity.kind = GoalKind.SESSIONS_PER_WEEK;
                entity.target = validated.targetSessionsPerWeek();
                entity.startsOn = validated.startsOn().toString();
                entity.endsOn = validated.endsOn() == null ? null : validated.endsOn().toString();
                entity.isActive = true;
                entity.createdAt = now;
                entity.updatedAt = now;
                entity.syncStatus = SyncStatus.PENDING;
                dao.insert(entity);
            });
            return validated.id();
        }, onSaved, error -> onError.accept(unwrap(error)));
    }

    public void clearActiveWeeklyGoal(Runnable onDone, Consumer<Throwable> onError) {
        executors.runOnDisk(() -> {
            long now = clock.millis();
            String ownerId = users.requireCurrentUserId();
            database.runInTransaction(() -> {
                GoalEntity active = dao.findActiveByKind(GoalKind.SESSIONS_PER_WEEK);
                if (active != null) {
                    dao.softDelete(ownerId, active.id, now);
                }
            });
            return null;
        }, ignored -> onDone.run(), onError);
    }

    private static Throwable unwrap(Throwable error) {
        Throwable current = error;
        while (current instanceof IllegalStateException && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }
}
