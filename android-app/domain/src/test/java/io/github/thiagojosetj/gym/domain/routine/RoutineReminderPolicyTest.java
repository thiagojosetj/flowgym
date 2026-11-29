package io.github.thiagojosetj.gym.domain.routine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class RoutineReminderPolicyTest {

    private static final LocalDate MONDAY_ANCHOR = LocalDate.of(2026, 9, 21);

    private static Routine threeDayCycle() {
        return new Routine(
                "r-cycle",
                "Ciclo ABC",
                RoutineKind.CYCLE,
                MONDAY_ANCHOR,
                Arrays.asList(
                        RoutineSlot.workout(0, "tpl-a", "A"),
                        RoutineSlot.workout(1, "tpl-b", "B"),
                        RoutineSlot.rest(2, "Descanso")));
    }

    @Test
    public void disabledOrInvalidLeadMinutesReturnsNullOrThrows() {
        assertThrows(IllegalArgumentException.class, () ->
                new RoutineReminderConfig(true, LocalTime.of(8, 0), -1));
        assertThrows(IllegalArgumentException.class, () ->
                new RoutineReminderConfig(true, LocalTime.of(8, 0), 721));

        RoutineReminderConfig disabled = new RoutineReminderConfig(false, LocalTime.of(8, 0), 30);
        assertNull(RoutineReminderPolicy.nextReminder(
                threeDayCycle(),
                Collections.emptyList(),
                Collections.emptyList(),
                disabled,
                LocalDateTime.of(MONDAY_ANCHOR, LocalTime.of(6, 0))));
    }

    @Test
    public void computesNextReminderRespectingLeadTimeExactBoundaryAndAdjustments() {
        Routine cycle = threeDayCycle();
        RoutineReminderConfig config = new RoutineReminderConfig(true, LocalTime.of(18, 0), 60);

        // At 16:59 on Monday, reminder for Monday's workout fires at 17:00.
        RoutineReminderPolicy.NextReminder mondayReminder = RoutineReminderPolicy.nextReminder(
                cycle, Collections.emptyList(), Collections.emptyList(), config,
                LocalDateTime.of(MONDAY_ANCHOR, LocalTime.of(16, 59)));
        assertNotNull(mondayReminder);
        assertEquals(MONDAY_ANCHOR, mondayReminder.workoutDate());
        assertEquals("tpl-a", mondayReminder.templateId());
        assertEquals(LocalDateTime.of(MONDAY_ANCHOR, LocalTime.of(17, 0)),
                mondayReminder.triggerAt());

        // At exact 17:00 boundary, strictly-after skips Monday and schedules Tuesday (B at 17:00).
        RoutineReminderPolicy.NextReminder afterBoundary = RoutineReminderPolicy.nextReminder(
                cycle, Collections.emptyList(), Collections.emptyList(), config,
                LocalDateTime.of(MONDAY_ANCHOR, LocalTime.of(17, 0)));
        assertNotNull(afterBoundary);
        assertEquals(MONDAY_ANCHOR.plusDays(1), afterBoundary.workoutDate());
        assertEquals("tpl-b", afterBoundary.templateId());

        // Completing Monday and skipping Tuesday skips Wednesday (REST) and targets Thursday (A).
        List<RoutineAdjustment> adj = Collections.singletonList(
                RoutineAdjustment.skip("sk-tue", MONDAY_ANCHOR.plusDays(1), 10L));
        List<RoutineSession> sessions = Collections.singletonList(
                RoutineSession.forRoutine("s1", MONDAY_ANCHOR, "tpl-a", cycle.id(), MONDAY_ANCHOR));
        RoutineReminderPolicy.NextReminder afterSkipAndRest = RoutineReminderPolicy.nextReminder(
                cycle, adj, sessions, config,
                LocalDateTime.of(MONDAY_ANCHOR, LocalTime.of(10, 0)));
        assertNotNull(afterSkipAndRest);
        assertEquals(MONDAY_ANCHOR.plusDays(3), afterSkipAndRest.workoutDate());
        assertEquals("tpl-a", afterSkipAndRest.templateId());
    }

    @Test
    public void reminderLeadTimeCrossingMidnightTargetsPreviousEvening() {
        Routine cycle = threeDayCycle();
        // 06:00 workout with 120 min lead => trigger at 04:00? Test crossing midnight: 01:00 with 120 min => 23:00 previous day!
        RoutineReminderConfig earlyConfig = new RoutineReminderConfig(true, LocalTime.of(1, 0), 120);
        // At 22:30 on Monday (after Monday's 2026-09-20 23:00 trigger already passed),
        // Tuesday's workout (2026-09-22 01:00 - 120m) triggers at Monday 2026-09-21 23:00.
        RoutineReminderPolicy.NextReminder crossing = RoutineReminderPolicy.nextReminder(
                cycle,
                Collections.emptyList(),
                Collections.singletonList(RoutineSession.forRoutine(
                        "s1", MONDAY_ANCHOR, "tpl-a", cycle.id(), MONDAY_ANCHOR)),
                earlyConfig,
                LocalDateTime.of(MONDAY_ANCHOR, LocalTime.of(22, 30)));
        assertNotNull(crossing);
        assertEquals(MONDAY_ANCHOR.plusDays(1), crossing.workoutDate());
        assertEquals(LocalDateTime.of(MONDAY_ANCHOR, LocalTime.of(23, 0)), crossing.triggerAt());
    }
}
