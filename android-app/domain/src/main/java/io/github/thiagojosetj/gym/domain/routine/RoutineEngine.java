package io.github.thiagojosetj.gym.domain.routine;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Resolves daily routine plans, before/after adjustment previews, and the next workout
 * without rewriting historical days or mutating persisted state (PRODUCT_SPEC §12.1–§12.2).
 */
public final class RoutineEngine {

    private static final Comparator<RoutineAdjustment> BY_ORDER =
            Comparator.comparing(RoutineAdjustment::effectiveDate)
                    .thenComparingLong(RoutineAdjustment::createdAtMillis)
                    .thenComparing(RoutineAdjustment::id);

    private RoutineEngine() {
    }

    public static PlannedDay dayAt(Routine routine,
                                   List<RoutineAdjustment> adjustments,
                                   List<RoutineSession> sessions,
                                   LocalDate date,
                                   LocalDate today) {
        Objects.requireNonNull(routine, "routine is required");
        Objects.requireNonNull(date, "date is required");
        Objects.requireNonNull(today, "today is required");
        List<PlannedDay> one = schedule(routine, adjustments, sessions, today, date, date);
        return one.get(0);
    }

    /**
     * Builds the resolved schedule for every inclusive day in {@code [from, to]}.
     */
    public static List<PlannedDay> schedule(Routine routine,
                                            List<RoutineAdjustment> adjustments,
                                            List<RoutineSession> sessions,
                                            LocalDate today,
                                            LocalDate from,
                                            LocalDate to) {
        Objects.requireNonNull(routine, "routine is required");
        Objects.requireNonNull(today, "today is required");
        Objects.requireNonNull(from, "from is required");
        Objects.requireNonNull(to, "to is required");
        if (to.isBefore(from)) {
            throw new IllegalArgumentException("to must not be before from");
        }

        TimelineIndex index = TimelineIndex.from(routine, adjustments, sessions);
        List<PlannedDay> result = new ArrayList<>();

        LocalDate evalStart = from.isBefore(routine.anchorDate()) ? routine.anchorDate() : from;
        CycleCursor cursor = routine.kind() == RoutineKind.CYCLE && !to.isBefore(evalStart)
                ? advanceCursorTo(routine, index.shifts, evalStart)
                : null;

        LocalDate current = from;
        while (!current.isAfter(to)) {
            if (current.isBefore(routine.anchorDate())) {
                result.add(new PlannedDay(
                        current,
                        PlannedDay.DayKind.BEFORE_ROUTINE,
                        null,
                        null,
                        PlannedDay.DayStatus.BEFORE_ROUTINE,
                        false,
                        0));
            } else {
                if (routine.kind() == RoutineKind.CYCLE && cursor != null) {
                    if (current.isAfter(evalStart)) {
                        cursor.stepOneDay(routine.cycleLength());
                    }
                    cursor.applyShiftsOn(current, index.shiftsByDate, routine.cycleLength());
                }
                result.add(resolveDay(routine, current, today, cursor, index));
            }
            current = current.plusDays(1);
        }
        return Collections.unmodifiableList(result);
    }

    /**
     * Validates a candidate adjustment and builds a before/after preview over {@code [from, to]}.
     */
    public static SchedulePreview previewAdjustment(Routine routine,
                                                    List<RoutineAdjustment> existingAdjustments,
                                                    RoutineAdjustment candidate,
                                                    List<RoutineSession> sessions,
                                                    LocalDate today,
                                                    LocalDate from,
                                                    LocalDate to) {
        Objects.requireNonNull(routine, "routine is required");
        Objects.requireNonNull(candidate, "candidate is required");
        Objects.requireNonNull(today, "today is required");
        Objects.requireNonNull(from, "from is required");
        Objects.requireNonNull(to, "to is required");

        if (candidate.effectiveDate().isBefore(routine.anchorDate())
                || candidate.effectiveDate().isBefore(today)) {
            throw new IllegalArgumentException(
                    "adjustment effectiveDate must be today or later and not before the routine anchor");
        }
        if (routine.kind() == RoutineKind.WEEKLY
                && candidate.kind() == RoutineAdjustment.Kind.SHIFT) {
            throw new IllegalArgumentException(
                    "WEEKLY routine does not shift (PRODUCT_SPEC §12.1)");
        }
        PlannedDay currentTarget = dayAt(
                routine, existingAdjustments, sessions, candidate.effectiveDate(), today);
        if (currentTarget.hasDecidedWorkout()) {
            throw new IllegalArgumentException("cannot change a completed or skipped workout");
        }
        if (candidate.kind() == RoutineAdjustment.Kind.SKIP && !currentTarget.isWorkoutDay()) {
            throw new IllegalArgumentException("cannot skip a day without a workout");
        }

        List<PlannedDay> before = schedule(routine, existingAdjustments, sessions, today, from, to);
        List<RoutineAdjustment> combined = new ArrayList<>();
        if (existingAdjustments != null) {
            combined.addAll(existingAdjustments);
        }
        combined.add(candidate);
        preserveDecidedWorkouts(routine, existingAdjustments, combined, sessions, today, candidate);
        List<PlannedDay> after = schedule(routine, combined, sessions, today, from, to);
        return new SchedulePreview(before, after);
    }

    /** A shift can also affect a future date already skipped or completed after a clock change. */
    private static void preserveDecidedWorkouts(Routine routine, List<RoutineAdjustment> existing,
                                                List<RoutineAdjustment> adjusted,
                                                List<RoutineSession> sessions, LocalDate today,
                                                RoutineAdjustment candidate) {
        if (candidate.kind() != RoutineAdjustment.Kind.SHIFT) {
            return;
        }
        Set<LocalDate> protectedDates = new HashSet<>();
        if (existing != null) {
            for (RoutineAdjustment adjustment : existing) {
                if (adjustment != null && adjustment.kind() == RoutineAdjustment.Kind.SKIP) {
                    protectedDates.add(adjustment.effectiveDate());
                }
            }
        }
        if (sessions != null) {
            for (RoutineSession session : sessions) {
                if (session == null) {
                    continue;
                }
                protectedDates.add(session.localDate());
                if (routine.id().equals(session.routineId()) && session.routineDate() != null) {
                    protectedDates.add(session.routineDate());
                }
            }
        }
        for (LocalDate date : protectedDates) {
            if (date.isBefore(candidate.effectiveDate())) {
                continue;
            }
            PlannedDay original = dayAt(routine, existing, sessions, date, today);
            if (original.hasDecidedWorkout()
                    && !original.equals(dayAt(routine, adjusted, sessions, date, today))) {
                throw new IllegalArgumentException("cannot shift a completed or skipped workout");
            }
        }
    }

    /**
     * Summarizes today's plan, the next actionable workout, and which actions are available.
     */
    public static NextWorkoutSummary nextWorkout(Routine routine,
                                                 List<RoutineAdjustment> adjustments,
                                                 List<RoutineSession> sessions,
                                                 LocalDate today) {
        Objects.requireNonNull(routine, "routine is required");
        Objects.requireNonNull(today, "today is required");

        PlannedDay todayPlan = dayAt(routine, adjustments, sessions, today, today);
        int horizonDays = Math.max(
                routine.cycleLength() + RoutineRules.MAX_SHIFT_DAYS + 7, 60);
        LocalDate searchStart = today.isBefore(routine.anchorDate())
                ? routine.anchorDate()
                : today;
        LocalDate searchEnd = searchStart.plusDays(horizonDays);
        List<PlannedDay> upcoming = schedule(
                routine, adjustments, sessions, today, today, searchEnd);

        PlannedDay nextWorkout = null;
        for (int i = 0; i < upcoming.size(); i++) {
            PlannedDay day = upcoming.get(i);
            if (!day.isWorkoutDay()) {
                continue;
            }
            if (day.status() == PlannedDay.DayStatus.PENDING
                    || day.status() == PlannedDay.DayStatus.UPCOMING) {
                nextWorkout = day;
                break;
            }
        }

        int daysUntil = nextWorkout == null
                ? -1
                : (int) ChronoUnit.DAYS.between(today, nextWorkout.date());
        boolean onOrAfterAnchor = !today.isBefore(routine.anchorDate());
        boolean isCycle = routine.kind() == RoutineKind.CYCLE;
        int firstChangeableDay = todayPlan.hasDecidedWorkout() ? 1 : 0;
        boolean canAdvance = isCycle && onOrAfterAnchor && nextWorkout != null
                && daysUntil > firstChangeableDay;
        boolean canReschedule = isCycle && onOrAfterAnchor && nextWorkout != null;
        boolean canSkip = todayPlan.isWorkoutDay()
                && todayPlan.status() == PlannedDay.DayStatus.PENDING;
        return new NextWorkoutSummary(
                todayPlan, nextWorkout, daysUntil, canAdvance, canReschedule, canSkip);
    }

    private static PlannedDay resolveDay(Routine routine,
                                         LocalDate date,
                                         LocalDate today,
                                         CycleCursor cursor,
                                         TimelineIndex index) {
        RoutineAdjustment dayAdjustment = index.dayAdjustmentsByDate.get(date);
        List<RoutineSession> sessionsOnDate = index.sessionsByDate.getOrDefault(
                date, Collections.emptyList());
        int totalSessionsOnDate = sessionsOnDate.size();

        if (cursor != null && cursor.deferredRemaining > 0L) {
            if (dayAdjustment != null
                    && dayAdjustment.kind() == RoutineAdjustment.Kind.SUBSTITUTE) {
                return resolveWorkoutDay(
                        date,
                        today,
                        dayAdjustment.templateId(),
                        null,
                        dayAdjustment,
                        true,
                        sessionsOnDate,
                        index);
            }
            PlannedDay.DayStatus restStatus = date.isAfter(today)
                    ? PlannedDay.DayStatus.UPCOMING
                    : PlannedDay.DayStatus.RESCHEDULED;
            return new PlannedDay(
                    date,
                    PlannedDay.DayKind.RESCHEDULED_REST,
                    null,
                    null,
                    restStatus,
                    false,
                    totalSessionsOnDate);
        }

        RoutineSlot slot = routine.kind() == RoutineKind.WEEKLY
                ? routine.baseSlotFor(date)
                : routine.slots().get(cursor.cycleIndex);

        if (dayAdjustment != null && dayAdjustment.kind() == RoutineAdjustment.Kind.SUBSTITUTE) {
            return resolveWorkoutDay(
                    date,
                    today,
                    dayAdjustment.templateId(),
                    slot.label(),
                    dayAdjustment,
                    true,
                    sessionsOnDate,
                    index);
        }

        if (slot.isRest()) {
            PlannedDay.DayStatus restStatus = date.isAfter(today)
                    ? PlannedDay.DayStatus.UPCOMING
                    : PlannedDay.DayStatus.REST_HONORED;
            return new PlannedDay(
                    date,
                    PlannedDay.DayKind.REST,
                    null,
                    slot.label(),
                    restStatus,
                    false,
                    totalSessionsOnDate);
        }

        if (dayAdjustment != null && dayAdjustment.kind() == RoutineAdjustment.Kind.SKIP) {
            return new PlannedDay(
                    date,
                    PlannedDay.DayKind.WORKOUT,
                    slot.templateId(),
                    slot.label(),
                    PlannedDay.DayStatus.SKIPPED,
                    false,
                    totalSessionsOnDate);
        }

        return resolveWorkoutDay(
                date,
                today,
                slot.templateId(),
                slot.label(),
                dayAdjustment,
                false,
                sessionsOnDate,
                index);
    }

    private static PlannedDay resolveWorkoutDay(LocalDate date,
                                                LocalDate today,
                                                String effectiveTemplateId,
                                                String label,
                                                RoutineAdjustment dayAdjustment,
                                                boolean substituted,
                                                List<RoutineSession> sessionsOnDate,
                                                TimelineIndex index) {
        String subSessionId = dayAdjustment == null ? null : dayAdjustment.sessionId();
        List<RoutineSession> linked = index.sessionsByRoutineDate.getOrDefault(
                date, Collections.emptyList());

        boolean completed = hasMatchingSession(
                date, effectiveTemplateId, subSessionId, linked, sessionsOnDate, index);

        int sameDayMatched = countMatchedSessionsOnDate(
                date, effectiveTemplateId, subSessionId, sessionsOnDate, index);
        int extraSessions = Math.max(0, sessionsOnDate.size() - sameDayMatched);

        PlannedDay.DayStatus status;
        if (completed) {
            status = PlannedDay.DayStatus.COMPLETED;
        } else if (date.isBefore(today)) {
            status = PlannedDay.DayStatus.MISSED;
        } else if (date.equals(today)) {
            status = PlannedDay.DayStatus.PENDING;
        } else {
            status = PlannedDay.DayStatus.UPCOMING;
        }

        return new PlannedDay(
                date,
                PlannedDay.DayKind.WORKOUT,
                effectiveTemplateId,
                label,
                status,
                substituted,
                extraSessions);
    }

    private static boolean hasMatchingSession(LocalDate date,
                                              String effectiveTemplateId,
                                              String subSessionId,
                                              List<RoutineSession> linkedToRoutineDate,
                                              List<RoutineSession> sessionsOnDate,
                                              TimelineIndex index) {
        if (!linkedToRoutineDate.isEmpty()) {
            return true;
        }
        if (subSessionId != null && index.sessionIds.contains(subSessionId)) {
            return true;
        }
        for (RoutineSession session : sessionsOnDate) {
            if (isImplicitMatch(date, effectiveTemplateId, session)) {
                return true;
            }
        }
        return false;
    }

    private static int countMatchedSessionsOnDate(LocalDate date,
                                                  String effectiveTemplateId,
                                                  String subSessionId,
                                                  List<RoutineSession> sessionsOnDate,
                                                  TimelineIndex index) {
        // Count the first session on this date that matches the slot as fulfilling it;
        // any additional sessions logged on the same date are extra workouts.
        for (RoutineSession session : sessionsOnDate) {
            if (date.equals(session.routineDate()) && index.routineMatches(session)) {
                return 1;
            }
            if (subSessionId != null && subSessionId.equals(session.sessionId())) {
                return 1;
            }
            if (isImplicitMatch(date, effectiveTemplateId, session)) {
                return 1;
            }
        }
        return 0;
    }

    private static boolean isImplicitMatch(LocalDate date,
                                           String effectiveTemplateId,
                                           RoutineSession session) {
        return session.routineId() == null
                && date.equals(session.localDate())
                && effectiveTemplateId.equals(session.templateId());
    }

    /**
     * Advances a cycle cursor in O(shifts before {@code evalStart}) time so queries far after
     * {@code anchorDate} stay constant-time per day requested.
     */
    private static CycleCursor advanceCursorTo(Routine routine,
                                               List<RoutineAdjustment> sortedShifts,
                                               LocalDate evalStart) {
        CycleCursor cursor = new CycleCursor(0, 0L);
        LocalDate at = routine.anchorDate();
        int cycleLength = routine.cycleLength();

        for (RoutineAdjustment shift : sortedShifts) {
            if (!shift.effectiveDate().isBefore(evalStart)) {
                break;
            }
            if (shift.effectiveDate().isBefore(routine.anchorDate())) {
                continue;
            }
            long gap = ChronoUnit.DAYS.between(at, shift.effectiveDate());
            cursor.advanceDays(gap, cycleLength);
            at = shift.effectiveDate();
            cursor.applyShift(shift.days(), cycleLength);
        }

        long remaining = ChronoUnit.DAYS.between(at, evalStart);
        cursor.advanceDays(remaining, cycleLength);
        return cursor;
    }

    private static final class TimelineIndex {
        final String routineId;
        final List<RoutineAdjustment> shifts;
        final Map<LocalDate, List<RoutineAdjustment>> shiftsByDate;
        final Map<LocalDate, RoutineAdjustment> dayAdjustmentsByDate;
        final Map<LocalDate, List<RoutineSession>> sessionsByDate;
        final Map<LocalDate, List<RoutineSession>> sessionsByRoutineDate;
        final Set<String> sessionIds;

        private TimelineIndex(String routineId,
                              List<RoutineAdjustment> shifts,
                              Map<LocalDate, List<RoutineAdjustment>> shiftsByDate,
                              Map<LocalDate, RoutineAdjustment> dayAdjustmentsByDate,
                              Map<LocalDate, List<RoutineSession>> sessionsByDate,
                              Map<LocalDate, List<RoutineSession>> sessionsByRoutineDate,
                              Set<String> sessionIds) {
            this.routineId = routineId;
            this.shifts = shifts;
            this.shiftsByDate = shiftsByDate;
            this.dayAdjustmentsByDate = dayAdjustmentsByDate;
            this.sessionsByDate = sessionsByDate;
            this.sessionsByRoutineDate = sessionsByRoutineDate;
            this.sessionIds = sessionIds;
        }

        boolean routineMatches(RoutineSession session) {
            return routineId.equals(session.routineId());
        }

        static TimelineIndex from(Routine routine,
                                  List<RoutineAdjustment> adjustments,
                                  List<RoutineSession> sessions) {
            List<RoutineAdjustment> sortedAdjustments = new ArrayList<>();
            if (adjustments != null) {
                for (RoutineAdjustment adjustment : adjustments) {
                    if (adjustment != null) {
                        sortedAdjustments.add(adjustment);
                    }
                }
            }
            sortedAdjustments.sort(BY_ORDER);

            List<RoutineAdjustment> shifts = new ArrayList<>();
            Map<LocalDate, List<RoutineAdjustment>> shiftsByDate = new HashMap<>();
            Map<LocalDate, RoutineAdjustment> dayAdjustmentsByDate = new HashMap<>();

            for (RoutineAdjustment adjustment : sortedAdjustments) {
                if (adjustment.kind() == RoutineAdjustment.Kind.SHIFT) {
                    if (routine.kind() == RoutineKind.CYCLE) {
                        shifts.add(adjustment);
                        shiftsByDate
                                .computeIfAbsent(adjustment.effectiveDate(), ignored -> new ArrayList<>())
                                .add(adjustment);
                    }
                } else {
                    // Later adjustment on the same day overrides an earlier one.
                    dayAdjustmentsByDate.put(adjustment.effectiveDate(), adjustment);
                }
            }

            Map<LocalDate, List<RoutineSession>> sessionsByDate = new HashMap<>();
            Map<LocalDate, List<RoutineSession>> sessionsByRoutineDate = new HashMap<>();
            Set<String> sessionIds = new HashSet<>();

            if (sessions != null) {
                for (RoutineSession session : sessions) {
                    if (session == null) {
                        continue;
                    }
                    sessionIds.add(session.sessionId());
                    if (routine.id().equals(session.routineId()) && session.routineDate() != null) {
                        sessionsByRoutineDate
                                .computeIfAbsent(session.routineDate(), ignored -> new ArrayList<>())
                                .add(session);
                        // Sessions explicitly tied to a different routineDate do not count as an
                        // extra workout on localDate (e.g. a workout finished past midnight).
                        if (!session.localDate().equals(session.routineDate())) {
                            continue;
                        }
                    }
                    sessionsByDate
                            .computeIfAbsent(session.localDate(), ignored -> new ArrayList<>())
                            .add(session);
                }
            }

            return new TimelineIndex(
                    routine.id(),
                    shifts,
                    shiftsByDate,
                    dayAdjustmentsByDate,
                    sessionsByDate,
                    sessionsByRoutineDate,
                    sessionIds);
        }
    }

    private static final class CycleCursor {
        int cycleIndex;
        long deferredRemaining;

        CycleCursor(int cycleIndex, long deferredRemaining) {
            this.cycleIndex = cycleIndex;
            this.deferredRemaining = deferredRemaining;
        }

        void stepOneDay(int cycleLength) {
            if (deferredRemaining > 0L) {
                deferredRemaining--;
            } else {
                cycleIndex = (int) Math.floorMod((long) cycleIndex + 1L, (long) cycleLength);
            }
        }

        void advanceDays(long gap, int cycleLength) {
            if (gap <= 0L) {
                return;
            }
            long usedDeferred = Math.min(gap, deferredRemaining);
            deferredRemaining -= usedDeferred;
            long slotSteps = gap - usedDeferred;
            if (slotSteps > 0L) {
                cycleIndex = (int) Math.floorMod((long) cycleIndex + slotSteps, (long) cycleLength);
            }
        }

        void applyShiftsOn(LocalDate date,
                           Map<LocalDate, List<RoutineAdjustment>> shiftsByDate,
                           int cycleLength) {
            List<RoutineAdjustment> onDate = shiftsByDate.get(date);
            if (onDate == null) {
                return;
            }
            for (RoutineAdjustment shift : onDate) {
                applyShift(shift.days(), cycleLength);
            }
        }

        void applyShift(int days, int cycleLength) {
            if (days > 0) {
                deferredRemaining += days;
                return;
            }
            long advance = -((long) days);
            long cancel = Math.min(advance, deferredRemaining);
            deferredRemaining -= cancel;
            long extra = advance - cancel;
            if (extra > 0L) {
                cycleIndex = (int) Math.floorMod((long) cycleIndex + extra, (long) cycleLength);
            }
        }
    }
}
