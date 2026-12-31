package io.github.thiagojosetj.gym.data.repository;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.Transformations;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.function.Supplier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.dao.RoutineDao;
import io.github.thiagojosetj.gym.data.local.entity.*;
import io.github.thiagojosetj.gym.domain.routine.*;
import io.github.thiagojosetj.gym.domain.util.IdGenerator;

/** Persistent routines. Replacing a schedule archives it, retaining its adjustments and links. */
public final class RoutineRepository {
    public record Choice(String id, String name) {}
    public record Snapshot(Routine routine, List<RoutineAdjustment> adjustments,
                           List<RoutineSession> sessions, WeeklyGoal goal,
                           RoutineReminderConfig reminder, List<Choice> templates) {}

    private final AppDatabase db;
    private final RoutineDao dao;
    private final UserRepository users;
    private final ActiveSessionRepository active;
    private final AppExecutors executors;
    private final Clock clock;
    private final IdGenerator ids;
    private final Supplier<ZoneId> zone;

    public RoutineRepository(AppDatabase db, UserRepository users, ActiveSessionRepository active,
                             AppExecutors executors, Clock clock, IdGenerator ids) {
        this(db, users, active, executors, clock, ids, ZoneId::systemDefault);
    }

    public RoutineRepository(AppDatabase db, UserRepository users, ActiveSessionRepository active,
                             AppExecutors executors, Clock clock, IdGenerator ids, Supplier<ZoneId> zone) {
        this.db = db;
        this.dao = db.routineDao();
        this.users = users;
        this.active = active;
        this.executors = executors;
        this.clock = clock;
        this.ids = ids;
        this.zone = zone;
    }

    public LiveData<Snapshot> observe() {
        // Any table affecting the snapshot invalidates the same transactional read.
        return Transformations.switchMap(dao.observeChanges(), ignored -> {
            androidx.lifecycle.MutableLiveData<Snapshot> result = new androidx.lifecycle.MutableLiveData<>();
            executors.runOnDisk(this::readSnapshot, result::setValue, error -> {
                android.util.Log.e("RoutineRepository", "Unable to read routine");
                // An emitted null means the read failed. A successful snapshot with no
                // routine is a different state. Consumers must discard the old snapshot.
                result.setValue(null);
            });
            return result;
        });
    }

    private LocalDate today() {
        return clock.instant().atZone(zone.get()).toLocalDate();
    }

    /** Synchronous, transactional read. Call only on the disk executor. */
    public Snapshot readSnapshot() {
        return db.runInTransaction(() -> {
            RoutineEntity entity = dao.active();
            Routine routine = null;
            RoutineReminderConfig reminder = null;
            List<RoutineAdjustment> adjustments = new ArrayList<>();
            if (entity != null) {
                List<RoutineSlot> slots = new ArrayList<>();
                for (RoutineSlotEntity slot : dao.slots(entity.id)) {
                    slots.add(new RoutineSlot(slot.dayIndex, slot.templateId, slot.label));
                }
                routine = new Routine(entity.id, entity.name, RoutineKind.valueOf(entity.kind),
                        LocalDate.parse(entity.anchorDate), slots);
                reminder = new RoutineReminderConfig(entity.reminderEnabled,
                        LocalTime.parse(entity.reminderTime), entity.reminderLeadMinutes);
                for (RoutineAdjustmentEntity a : dao.adjustments(entity.id)) {
                    adjustments.add(new RoutineAdjustment(a.id, RoutineAdjustment.Kind.valueOf(a.kind),
                            LocalDate.parse(a.effectiveDate), a.days, a.templateId, a.sessionId, a.createdAt));
                }
            }
            List<RoutineSession> sessions = new ArrayList<>();
            for (WorkoutSessionEntity s : dao.sessions()) {
                sessions.add(new RoutineSession(s.id, LocalDate.parse(s.localDate), s.templateId,
                        s.routineId, s.routineDate == null ? null : LocalDate.parse(s.routineDate)));
            }
            GoalEntity g = dao.goal();
            WeeklyGoal goal = g == null ? null : new WeeklyGoal(g.id, g.target,
                    LocalDate.parse(g.startsOn), g.endsOn == null ? null : LocalDate.parse(g.endsOn));
            List<Choice> templates = new ArrayList<>();
            for (WorkoutTemplateEntity t : dao.templates()) {
                if (t.archivedAt == null) templates.add(new Choice(t.id, t.name));
            }
            return new Snapshot(routine, Collections.unmodifiableList(adjustments),
                    Collections.unmodifiableList(sessions), goal, reminder, Collections.unmodifiableList(templates));
        });
    }

    public void save(Routine routine, WeeklyGoal goal, RoutineReminderConfig reminder,
                     Runnable onDone, Consumer<Throwable> onError) {
        write(() -> {
            long now = clock.millis();
            String owner = users.requireCurrentUserId();
            if (routine != null) {
                if (reminder == null) throw new IllegalArgumentException("Reminder settings required");
                validateTemplates(routine);
                dao.archiveRoutines(now);
                RoutineEntity r = new RoutineEntity();
                r.id = routine.id();
                r.ownerUserId = owner;
                r.name = routine.name();
                r.kind = routine.kind().name();
                r.anchorDate = routine.anchorDate().toString();
                r.isActive = true;
                r.reminderEnabled = reminder.enabled();
                r.reminderTime = reminder.reminderTime().toString();
                r.reminderLeadMinutes = reminder.leadMinutes();
                r.createdAt = now;
                r.updatedAt = now;
                dao.insertRoutine(r);
                List<RoutineSlotEntity> slots = new ArrayList<>();
                for (RoutineSlot slot : routine.slots()) {
                    RoutineSlotEntity e = new RoutineSlotEntity();
                    e.id = ids.newId();
                    e.routineId = r.id;
                    e.dayIndex = slot.dayIndex();
                    e.templateId = slot.templateId();
                    e.label = slot.label();
                    slots.add(e);
                }
                dao.insertSlots(slots);
            }
            if (goal != null) {
                dao.archiveGoals(now);
                GoalEntity g = new GoalEntity();
                g.id = goal.id();
                g.ownerUserId = owner;
                g.kind = "SESSIONS_PER_WEEK";
                g.target = goal.targetSessionsPerWeek();
                g.startsOn = goal.startsOn().toString();
                g.endsOn = goal.endsOn() == null ? null : goal.endsOn().toString();
                g.isActive = true;
                g.createdAt = now;
                g.updatedAt = now;
                dao.insertGoal(g);
            }
        }, onDone, onError);
    }

    private void validateTemplates(Routine routine) {
        List<String> allowed = new ArrayList<>();
        for (WorkoutTemplateEntity t : dao.templates()) {
            if (t.archivedAt == null) allowed.add(t.id);
        }
        for (RoutineSlot slot : routine.slots()) {
            if (slot.isWorkout() && !allowed.contains(slot.templateId())) {
                throw new IllegalArgumentException("Template unavailable");
            }
        }
    }

    public void adjust(String routineId, RoutineAdjustment adjustment, Runnable onDone,
                       Consumer<Throwable> onError) {
        write(() -> {
            requireActive(routineId);
            Snapshot snapshot = readSnapshot();
            LocalDate today = today();
            if (adjustment.effectiveDate().isBefore(today)) {
                throw new IllegalArgumentException("Past days cannot be changed");
            }
            WorkoutSessionEntity running = db.sessionDao().findActive();
            if (running != null) {
                // A routine workout already started belongs to its original plan until it ends.
                LocalDate runningDate = routineId.equals(running.routineId) && running.routineDate != null
                        ? LocalDate.parse(running.routineDate) : LocalDate.parse(running.localDate);
                PlannedDay runningPlan = RoutineEngine.dayAt(snapshot.routine(), snapshot.adjustments(),
                        snapshot.sessions(), runningDate, today);
                boolean belongs = routineId.equals(running.routineId)
                        || (running.routineId == null && running.templateId != null
                            && running.templateId.equals(runningPlan.templateId()));
                boolean affectsRunning = adjustment.effectiveDate().equals(runningDate)
                        || (adjustment.kind() == RoutineAdjustment.Kind.SHIFT
                            && adjustment.effectiveDate().isBefore(runningDate));
                if (belongs && affectsRunning) {
                    throw new IllegalArgumentException("Cannot change a workout in progress");
                }
            }
            RoutineEngine.previewAdjustment(snapshot.routine(), snapshot.adjustments(), adjustment,
                    snapshot.sessions(), today, adjustment.effectiveDate(), adjustment.effectiveDate());
            if (adjustment.templateId() != null) {
                boolean found = false;
                for (WorkoutTemplateEntity t : dao.templates()) {
                    if (t.id.equals(adjustment.templateId()) && t.archivedAt == null) found = true;
                }
                if (!found) throw new IllegalArgumentException("Template unavailable");
            }
            RoutineAdjustmentEntity a = new RoutineAdjustmentEntity();
            a.id = adjustment.id();
            a.routineId = routineId;
            a.kind = adjustment.kind().name();
            a.effectiveDate = adjustment.effectiveDate().toString();
            a.days = adjustment.days();
            a.templateId = adjustment.templateId();
            a.sessionId = adjustment.sessionId();
            a.createdAt = adjustment.createdAtMillis();
            dao.insertAdjustment(a);
        }, onDone, onError);
    }

    /** Updates preferences without changing the schedule. Null arguments leave them unchanged. */
    public void configure(WeeklyGoal goal, RoutineReminderConfig reminder, Runnable onDone,
                          Consumer<Throwable> onError) {
        write(() -> {
            long now = clock.millis();
            if (reminder != null) {
                RoutineEntity r = dao.active();
                if (r == null) throw new IllegalArgumentException("No active routine");
                dao.configureReminder(r.id, reminder.enabled(), reminder.reminderTime().toString(),
                        reminder.leadMinutes(), now);
            }
            if (goal != null) {
                GoalEntity current = dao.goal();
                if (current != null && current.id.equals(goal.id())) {
                    throw new IllegalArgumentException("A new goal requires a new id");
                }
                dao.archiveGoals(now);
                GoalEntity g = new GoalEntity();
                g.id = goal.id();
                g.ownerUserId = users.requireCurrentUserId();
                g.kind = "SESSIONS_PER_WEEK";
                g.target = goal.targetSessionsPerWeek();
                g.startsOn = goal.startsOn().toString();
                g.endsOn = goal.endsOn() == null ? null : goal.endsOn().toString();
                g.isActive = true;
                g.createdAt = now;
                g.updatedAt = now;
                dao.insertGoal(g);
            }
        }, onDone, onError);
    }

    public void deactivate(String routineId, Runnable onDone, Consumer<Throwable> onError) {
        write(() -> {
            requireActive(routineId);
            dao.archiveRoutines(clock.millis());
        }, onDone, onError);
    }

    private void requireActive(String id) {
        RoutineEntity r = dao.active();
        if (r == null || !r.id.equals(id)) throw new IllegalArgumentException("Routine unavailable");
    }

    public void start(String routineId, LocalDate routineDate, String templateId,
                      Consumer<String> onStarted, Consumer<Throwable> onError) {
        Runnable validate = () -> {
            requireActive(routineId);
            if (routineDate == null || templateId == null) throw new IllegalArgumentException("Missing plan");
            LocalDate today = today();
            if (!today.equals(routineDate)) throw new IllegalArgumentException("Only today's workout can start");
            Snapshot snapshot = readSnapshot();
            PlannedDay day = RoutineEngine.dayAt(snapshot.routine(), snapshot.adjustments(),
                    snapshot.sessions(), routineDate, today);
            if (!day.isWorkoutDay() || day.status() != PlannedDay.DayStatus.PENDING
                    || !templateId.equals(day.templateId())) {
                throw new IllegalArgumentException("Workout does not match the plan");
            }
            boolean found = false;
            for (WorkoutTemplateEntity t : dao.templates()) {
                if (t.id.equals(templateId) && t.archivedAt == null) found = true;
            }
            if (!found) throw new IllegalArgumentException("Template unavailable");
        };
        active.startFromRoutine(templateId, routineId, routineDate == null ? null : routineDate.toString(),
                validate, onStarted, onError);
    }

    /** An extra must still be a different workout when the confirmation reaches the disk. */
    public void startExtra(String routineId, LocalDate chosenDate, String templateId,
                           Consumer<String> onStarted, Consumer<Throwable> onError) {
        active.startFromRoutine(templateId, null, null, () -> {
            requireActive(routineId);
            LocalDate today = today();
            if (!today.equals(chosenDate)) throw new IllegalArgumentException("Expired selection");
            Snapshot current = readSnapshot();
            PlannedDay day = RoutineEngine.dayAt(current.routine(), current.adjustments(),
                    current.sessions(), today, today);
            if (templateId == null || templateId.equals(day.templateId())
                    || current.templates().stream().noneMatch(t -> t.id().equals(templateId))) {
                throw new IllegalArgumentException("Choose a different available workout");
            }
        }, onStarted, onError);
    }

    private void write(Runnable action, Runnable onDone, Consumer<Throwable> onError) {
        executors.runOnDisk(() -> {
            db.runInTransaction(action);
            return null;
        }, ignored -> onDone.run(), onError);
    }
}
