package io.github.thiagojosetj.gym.data.repository;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.dao.GoalDao;
import io.github.thiagojosetj.gym.data.local.dao.RoutineDao;
import io.github.thiagojosetj.gym.data.local.entity.RoutineAdjustmentEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineSlotEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStatus;
import io.github.thiagojosetj.gym.data.local.row.TemplateNameRow;
import io.github.thiagojosetj.gym.domain.routine.AdherenceMetrics;
import io.github.thiagojosetj.gym.domain.routine.ConsistencyMetrics;
import io.github.thiagojosetj.gym.domain.routine.GoalKind;
import io.github.thiagojosetj.gym.domain.routine.NextWorkoutSummary;
import io.github.thiagojosetj.gym.domain.routine.PlannedDay;
import io.github.thiagojosetj.gym.domain.routine.Routine;
import io.github.thiagojosetj.gym.domain.routine.RoutineAdjustment;
import io.github.thiagojosetj.gym.domain.routine.RoutineEngine;
import io.github.thiagojosetj.gym.domain.routine.RoutineKind;
import io.github.thiagojosetj.gym.domain.routine.RoutineReminderConfig;
import io.github.thiagojosetj.gym.domain.routine.RoutineSession;
import io.github.thiagojosetj.gym.domain.routine.RoutineSlot;
import io.github.thiagojosetj.gym.domain.routine.SchedulePreview;
import io.github.thiagojosetj.gym.domain.routine.WeeklyGoal;
import io.github.thiagojosetj.gym.domain.routine.WeeklyGoalProgress;
import io.github.thiagojosetj.gym.domain.util.IdGenerator;
import io.github.thiagojosetj.gym.service.RoutineReminderScheduler;
import io.github.thiagojosetj.gym.ui.common.Today;

/**
 * Concrete repository for training routines, append-only schedule adjustments, and Home dashboard
 * metrics (PRODUCT_SPEC §12, ADR-0017, ADR-0043).
 */
public final class RoutineRepository {

    public static final class RoutineNotFoundException extends Exception {
        public RoutineNotFoundException(String routineId) {
            super("Routine not found: " + routineId);
        }
    }

    public record SavedRoutine(
            Routine routine,
            boolean active,
            RoutineReminderConfig reminder) {
    }

    public record HomeDashboard(
            @Nullable SavedRoutine activeRoutine,
            @Nullable NextWorkoutSummary nextWorkout,
            List<PlannedDay> upcomingDays,
            AdherenceMetrics adherence,
            ConsistencyMetrics consistency,
            @Nullable WeeklyGoal activeGoal,
            @Nullable WeeklyGoalProgress goalProgress,
            Map<String, String> templateNames,
            LocalDate today) {

        public HomeDashboard {
            upcomingDays = upcomingDays == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(upcomingDays));
            templateNames = templateNames == null
                    ? Collections.emptyMap()
                    : Collections.unmodifiableMap(new HashMap<>(templateNames));
        }
    }

    private final AppDatabase database;
    private final RoutineDao dao;
    private final GoalDao goalDao;
    private final UserRepository users;
    private final ActiveSessionRepository activeSessions;
    private final RoutineReminderScheduler routineReminders;
    private final AppExecutors executors;
    private final Clock clock;
    private final Supplier<ZoneId> zone;
    private final IdGenerator ids;

    public RoutineRepository(AppDatabase database, UserRepository users,
                             ActiveSessionRepository activeSessions,
                             RoutineReminderScheduler routineReminders,
                             AppExecutors executors, Clock clock, Supplier<ZoneId> zone,
                             IdGenerator ids) {
        this.database = database;
        this.dao = database.routineDao();
        this.goalDao = database.goalDao();
        this.users = users;
        this.activeSessions = activeSessions;
        this.routineReminders = routineReminders;
        this.executors = executors;
        this.clock = clock;
        this.zone = zone;
        this.ids = ids;
    }

    public LiveData<List<SavedRoutine>> observeRoutines() {
        return Transformations.switchMap(dao.observeRoutines(), entities -> {
            MutableLiveData<List<SavedRoutine>> result = new MutableLiveData<>();
            executors.runOnDisk(() -> mapRoutinesSync(entities), result::setValue,
                    error -> result.setValue(Collections.emptyList()));
            return result;
        });
    }

    /**
     * Single atomic dashboard read triggered by changes to routines, slots, adjustments, completed
     * sessions, goals, or templates so Home never renders split-brain emissions.
     */
    public LiveData<HomeDashboard> observeHomeDashboard() {
        return Transformations.switchMap(dao.observeDashboardTrigger(), trigger -> {
            MutableLiveData<HomeDashboard> result = new MutableLiveData<>();
            executors.runOnDisk(this::readHomeDashboardSync, result::setValue,
                    error -> result.setValue(emptyDashboard()));
            return result;
        });
    }

    public void loadRoutine(String routineId, Consumer<SavedRoutine> onResult,
                            Consumer<Throwable> onError) {
        executors.runOnDisk(() -> {
            RoutineEntity entity = requireRoutine(routineId);
            return toSavedRoutine(entity);
        }, onResult, error -> onError.accept(unwrap(error)));
    }

    public void previewAdjustment(String routineId, RoutineAdjustment candidate,
                                  LocalDate from, LocalDate to,
                                  Consumer<SchedulePreview> onResult,
                                  Consumer<Throwable> onError) {
        Objects.requireNonNull(candidate, "candidate is required");
        Objects.requireNonNull(from, "from is required");
        Objects.requireNonNull(to, "to is required");
        executors.runOnDisk(() -> database.runInTransaction(() -> {
            RoutineEntity entity = requireRoutine(routineId);
            Routine routine = RoutineMapper.toRoutine(entity, dao.findSlots(entity.id));
            List<RoutineAdjustment> adjustments = RoutineMapper.toAdjustments(
                    dao.findAdjustments(entity.id));
            List<RoutineSession> sessions = RoutineMapper.toSessions(
                    dao.findCompletedRoutineSessions());
            LocalDate today = Today.of(clock, zone.get());
            RoutineAdjustment normalized = withEventTime(
                    candidate, nextEventMillis(adjustments, candidate.createdAtMillis()));
            return RoutineEngine.previewAdjustment(
                    routine, adjustments, normalized, sessions, today, from, to);
        }), onResult, error -> onError.accept(unwrap(error)));
    }

    public void saveRoutine(@Nullable String routineId, String name, RoutineKind kind,
                            LocalDate anchorDate, List<RoutineSlot> slots,
                            RoutineReminderConfig reminder, boolean activate,
                            Consumer<String> onSaved, Consumer<Throwable> onError) {
        Objects.requireNonNull(reminder, "reminder is required");
        executors.runOnDisk(() -> {
            boolean isNew = routineId == null || routineId.trim().isEmpty();
            String id = isNew ? ids.newId() : routineId.trim();
            Routine validated = new Routine(id, name, kind, anchorDate, slots);
            long now = clock.millis();
            String ownerId = users.requireCurrentUserId();
            database.runInTransaction(() -> {
                if (activate) {
                    dao.deactivateAll(ownerId, now);
                }
                RoutineEntity entity;
                if (isNew) {
                    entity = new RoutineEntity();
                    entity.id = validated.id();
                    entity.ownerUserId = ownerId;
                    entity.createdAt = now;
                    entity.isActive = activate;
                } else {
                    entity = requireRoutine(id);
                    if (activate) {
                        entity.isActive = true;
                    }
                }
                entity.name = validated.name();
                entity.kind = validated.kind();
                entity.anchorDate = validated.anchorDate().toString();
                entity.reminderEnabled = reminder.enabled();
                entity.reminderTime = formatTime(reminder.reminderTime());
                entity.reminderLeadMinutes = reminder.leadMinutes();
                entity.updatedAt = now;
                entity.syncStatus = SyncStatus.PENDING;

                if (isNew) {
                    dao.insertRoutine(entity);
                } else {
                    dao.updateRoutine(entity);
                    dao.deleteSlots(entity.id);
                }
                dao.insertSlots(toSlotEntities(entity.id, validated.slots()));
                routineReminders.refreshSync();
            });
            return validated.id();
        }, onSaved, error -> onError.accept(unwrap(error)));
    }

    public void setActive(String routineId, Runnable onDone, Consumer<Throwable> onError) {
        executors.runOnDisk(() -> {
            long now = clock.millis();
            String ownerId = users.requireCurrentUserId();
            database.runInTransaction(() -> {
                requireRoutine(routineId);
                dao.deactivateAll(ownerId, now);
                dao.activate(ownerId, routineId, now);
                routineReminders.refreshSync();
            });
            return null;
        }, ignored -> onDone.run(), error -> onError.accept(unwrap(error)));
    }

    public void deactivateActive(Runnable onDone, Consumer<Throwable> onError) {
        executors.runOnDisk(() -> {
            long now = clock.millis();
            String ownerId = users.requireCurrentUserId();
            database.runInTransaction(() -> {
                dao.deactivateAll(ownerId, now);
                routineReminders.refreshSync();
            });
            return null;
        }, ignored -> onDone.run(), error -> onError.accept(unwrap(error)));
    }

    public void deleteRoutine(String routineId, Consumer<Boolean> onDeleted,
                              Consumer<Throwable> onError) {
        executors.runOnDisk(() -> {
            long now = clock.millis();
            String ownerId = users.requireCurrentUserId();
            return database.runInTransaction(() -> {
                boolean removed = dao.softDelete(ownerId, routineId, now) > 0;
                if (removed) {
                    routineReminders.refreshSync();
                }
                return removed;
            });
        }, onDeleted, error -> onError.accept(unwrap(error)));
    }

    public void updateReminder(String routineId, RoutineReminderConfig config,
                               Runnable onDone, Consumer<Throwable> onError) {
        Objects.requireNonNull(config, "config is required");
        executors.runOnDisk(() -> {
            long now = clock.millis();
            database.runInTransaction(() -> {
                RoutineEntity entity = requireRoutine(routineId);
                entity.reminderEnabled = config.enabled();
                entity.reminderTime = formatTime(config.reminderTime());
                entity.reminderLeadMinutes = config.leadMinutes();
                entity.updatedAt = now;
                entity.syncStatus = SyncStatus.PENDING;
                dao.updateRoutine(entity);
                routineReminders.refreshSync();
            });
            return null;
        }, ignored -> onDone.run(), error -> onError.accept(unwrap(error)));
    }

    public void recordShift(String routineId, LocalDate effectiveDate, int days,
                            Runnable onDone, Consumer<Throwable> onError) {
        recordAdjustment(routineId,
                RoutineAdjustment.shift(ids.newId(), effectiveDate, days, clock.millis()),
                onDone, onError);
    }

    public void recordSkip(String routineId, LocalDate effectiveDate,
                           Runnable onDone, Consumer<Throwable> onError) {
        recordAdjustment(routineId,
                RoutineAdjustment.skip(ids.newId(), effectiveDate, clock.millis()),
                onDone, onError);
    }

    public void recordAdjustment(String routineId, RoutineAdjustment candidate,
                                 Runnable onDone, Consumer<Throwable> onError) {
        Objects.requireNonNull(candidate, "candidate is required");
        executors.runOnDisk(() -> {
            long now = clock.millis();
            database.runInTransaction(() -> {
                RoutineEntity entity = requireRoutine(routineId);
                Routine routine = RoutineMapper.toRoutine(entity, dao.findSlots(entity.id));
                List<RoutineAdjustment> existing = RoutineMapper.toAdjustments(
                        dao.findAdjustments(entity.id));
                List<RoutineSession> sessions = RoutineMapper.toSessions(
                        dao.findCompletedRoutineSessions());
                LocalDate today = Today.of(clock, zone.get());
                RoutineAdjustment normalized = withEventTime(
                        candidate, nextEventMillis(existing, candidate.createdAtMillis()));
                RoutineEngine.previewAdjustment(
                        routine, existing, normalized, sessions, today, today, today);

                insertAdjustmentAndTouch(entity, normalized, now);
                routineReminders.refreshSync();
            });
            return null;
        }, ignored -> onDone.run(), error -> onError.accept(unwrap(error)));
    }

    public void startPlannedWorkout(String routineId, LocalDate routineDate, String templateId,
                                    Consumer<String> onStarted, Consumer<Throwable> onError) {
        Objects.requireNonNull(routineDate, "routineDate is required");
        activeSessions.startFromTemplate(templateId, routineId, routineDate, onStarted, onError);
    }

    /**
     * Atomically shifts a cyclic routine forward ({@code -daysUntilNext} days) and starts today's
     * resolved session linked to {@code routineId} and {@code today}. Rolls back cleanly if a
     * session is already active or the resolved template disagrees.
     */
    public void advanceAndStart(String routineId, LocalDate today, int daysUntilNext,
                                String nextTemplateId, Consumer<String> onStarted,
                                Consumer<Throwable> onError) {
        Objects.requireNonNull(today, "today is required");
        executors.runOnDisk(() -> database.runInTransaction(() -> {
            long now = clock.millis();
            RoutineEntity entity = requireRoutine(routineId);
            Routine routine = RoutineMapper.toRoutine(entity, dao.findSlots(entity.id));
            List<RoutineAdjustment> existing = RoutineMapper.toAdjustments(
                    dao.findAdjustments(entity.id));
            List<RoutineSession> sessions = RoutineMapper.toSessions(
                    dao.findCompletedRoutineSessions());

            long eventMillis = nextEventMillis(existing, now);
            RoutineAdjustment shift = RoutineAdjustment.shift(
                    ids.newId(), today, -daysUntilNext, eventMillis);
            SchedulePreview preview = RoutineEngine.previewAdjustment(
                    routine, existing, shift, sessions, today, today, today);
            PlannedDay resolvedToday = preview.after().get(0);
            if (!resolvedToday.isWorkoutDay() || !nextTemplateId.equals(resolvedToday.templateId())) {
                throw new IllegalArgumentException(
                        "Advancing did not resolve expected workout template: " + nextTemplateId);
            }

            String sessionId = activeSessions.startFromTemplateSync(
                    nextTemplateId, routineId, today);
            insertAdjustmentAndTouch(entity, shift, now);
            routineReminders.refreshSync();
            return sessionId;
        }), onStarted, error -> onError.accept(unwrap(error)));
    }

    /**
     * Atomically starts a replacement workout linked to {@code (routineId, today)} and records the
     * append-only {@code SUBSTITUTE} adjustment event citing that session.
     */
    public void substituteAndStart(String routineId, LocalDate today, String templateId,
                                   Consumer<String> onStarted, Consumer<Throwable> onError) {
        Objects.requireNonNull(today, "today is required");
        executors.runOnDisk(() -> database.runInTransaction(() -> {
            long now = clock.millis();
            RoutineEntity entity = requireRoutine(routineId);
            Routine routine = RoutineMapper.toRoutine(entity, dao.findSlots(entity.id));
            List<RoutineAdjustment> existing = RoutineMapper.toAdjustments(
                    dao.findAdjustments(entity.id));
            List<RoutineSession> sessions = RoutineMapper.toSessions(
                    dao.findCompletedRoutineSessions());

            String sessionId = activeSessions.startFromTemplateSync(templateId, routineId, today);
            long eventMillis = nextEventMillis(existing, now);
            RoutineAdjustment substitute = RoutineAdjustment.substitute(
                    ids.newId(), today, templateId, sessionId, eventMillis);
            RoutineEngine.previewAdjustment(
                    routine, existing, substitute, sessions, today, today, today);

            insertAdjustmentAndTouch(entity, substitute, now);
            routineReminders.refreshSync();
            return sessionId;
        }), onStarted, error -> onError.accept(unwrap(error)));
    }

    // ------------------------------------------------------------------ internals

    HomeDashboard readHomeDashboardSync() {
        return database.runInTransaction(() -> {
            LocalDate today = Today.of(clock, zone.get());
            RoutineEntity activeEntity = dao.findActive();
            List<RoutineSession> sessions = RoutineMapper.toSessions(
                    dao.findCompletedRoutineSessions());
            List<LocalDate> sessionDates = new ArrayList<>(sessions.size());
            for (RoutineSession session : sessions) {
                sessionDates.add(session.localDate());
            }
            ConsistencyMetrics consistency = ConsistencyMetrics.of(
                    sessionDates, today, DayOfWeek.MONDAY);
            WeeklyGoal activeGoal = RoutineMapper.toWeeklyGoal(
                    goalDao.findActiveByKind(GoalKind.SESSIONS_PER_WEEK));
            WeeklyGoalProgress goalProgress = activeGoal == null
                    ? null
                    : WeeklyGoalProgress.evaluate(
                            activeGoal, sessionDates, today, DayOfWeek.MONDAY);

            Map<String, String> templateNames = new HashMap<>();
            for (TemplateNameRow row : dao.findOwnedTemplateNames()) {
                templateNames.put(row.id, row.name);
            }

            if (activeEntity != null) {
                try {
                    SavedRoutine saved = toSavedRoutine(activeEntity);
                    List<RoutineAdjustment> adjustments = RoutineMapper.toAdjustments(
                            dao.findAdjustments(activeEntity.id));
                    NextWorkoutSummary nextWorkout = RoutineEngine.nextWorkout(
                            saved.routine(), adjustments, sessions, today);
                    List<PlannedDay> upcomingDays = RoutineEngine.schedule(
                            saved.routine(), adjustments, sessions, today, today, today.plusDays(6));
                    AdherenceMetrics adherence = AdherenceMetrics.of(
                            saved.routine(), adjustments, sessions, today);

                    return new HomeDashboard(
                            saved,
                            nextWorkout,
                            upcomingDays,
                            adherence,
                            consistency,
                            activeGoal,
                            goalProgress,
                            templateNames,
                            today);
                } catch (IllegalArgumentException | DateTimeParseException ignored) {
                    // Corrupt active routine row must not erase valid consistency, goals, or templates.
                }
            }
            return new HomeDashboard(
                    null,
                    null,
                    Collections.emptyList(),
                    AdherenceMetrics.NONE,
                    consistency,
                    activeGoal,
                    goalProgress,
                    templateNames,
                    today);
        });
    }

    private HomeDashboard emptyDashboard() {
        return new HomeDashboard(
                null,
                null,
                Collections.emptyList(),
                AdherenceMetrics.NONE,
                ConsistencyMetrics.EMPTY,
                null,
                null,
                Collections.emptyMap(),
                Today.of(clock, zone.get()));
    }

    private List<SavedRoutine> mapRoutinesSync(List<RoutineEntity> entities) {
        if (entities == null || entities.isEmpty()) {
            return Collections.emptyList();
        }
        return database.runInTransaction(() -> {
            List<SavedRoutine> result = new ArrayList<>(entities.size());
            for (RoutineEntity entity : entities) {
                try {
                    result.add(toSavedRoutine(entity));
                } catch (IllegalArgumentException | DateTimeParseException ignored) {
                    // Skip corrupt routine row instead of hiding valid routines.
                }
            }
            return Collections.unmodifiableList(result);
        });
    }

    private SavedRoutine toSavedRoutine(RoutineEntity entity) {
        return new SavedRoutine(
                RoutineMapper.toRoutine(entity, dao.findSlots(entity.id)),
                entity.isActive,
                RoutineMapper.toReminderConfig(entity));
    }

    private RoutineEntity requireRoutine(String routineId) {
        RoutineEntity entity = dao.findById(routineId);
        if (entity == null) {
            throw new IllegalStateException(new RoutineNotFoundException(routineId));
        }
        return entity;
    }

    private void insertAdjustmentAndTouch(RoutineEntity entity, RoutineAdjustment adjustment,
                                          long now) {
        RoutineAdjustmentEntity row = new RoutineAdjustmentEntity();
        row.id = adjustment.id();
        row.routineId = entity.id;
        row.kind = adjustment.kind();
        row.effectiveDate = adjustment.effectiveDate().toString();
        row.days = adjustment.days();
        row.templateId = adjustment.templateId();
        row.sessionId = adjustment.sessionId();
        row.createdAt = adjustment.createdAtMillis();
        dao.insertAdjustment(row);

        entity.updatedAt = now;
        entity.syncStatus = SyncStatus.PENDING;
        dao.updateRoutine(entity);
    }

    private List<RoutineSlotEntity> toSlotEntities(String routineId, List<RoutineSlot> slots) {
        List<RoutineSlotEntity> entities = new ArrayList<>(slots.size());
        for (RoutineSlot slot : slots) {
            RoutineSlotEntity entity = new RoutineSlotEntity();
            entity.id = ids.newId();
            entity.routineId = routineId;
            entity.dayIndex = slot.dayIndex();
            entity.templateId = slot.templateId();
            entity.label = slot.label();
            entities.add(entity);
        }
        return entities;
    }

    private static long nextEventMillis(List<RoutineAdjustment> existing, long candidateOrNow) {
        if (existing.isEmpty()) {
            return candidateOrNow;
        }
        long max = existing.get(0).createdAtMillis();
        for (int i = 1; i < existing.size(); i++) {
            max = Math.max(max, existing.get(i).createdAtMillis());
        }
        return Math.max(candidateOrNow, max + 1L);
    }

    private static RoutineAdjustment withEventTime(RoutineAdjustment source, long eventMillis) {
        if (source.createdAtMillis() == eventMillis) {
            return source;
        }
        return switch (source.kind()) {
            case SHIFT -> RoutineAdjustment.shift(
                    source.id(), source.effectiveDate(), source.days(), eventMillis);
            case SKIP -> RoutineAdjustment.skip(
                    source.id(), source.effectiveDate(), eventMillis);
            case SUBSTITUTE -> RoutineAdjustment.substitute(
                    source.id(), source.effectiveDate(), source.templateId(),
                    source.sessionId(), eventMillis);
        };
    }

    private static String formatTime(LocalTime time) {
        return String.format(Locale.US, "%02d:%02d", time.getHour(), time.getMinute());
    }

    private static Throwable unwrap(Throwable error) {
        Throwable current = error;
        while (current instanceof IllegalStateException && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }
}
