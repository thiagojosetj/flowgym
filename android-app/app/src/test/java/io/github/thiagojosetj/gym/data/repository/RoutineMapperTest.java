package io.github.thiagojosetj.gym.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import io.github.thiagojosetj.gym.data.local.entity.GoalEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineAdjustmentEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineEntity;
import io.github.thiagojosetj.gym.domain.routine.GoalKind;
import io.github.thiagojosetj.gym.domain.routine.RoutineAdjustment;
import io.github.thiagojosetj.gym.domain.routine.RoutineReminderConfig;
import io.github.thiagojosetj.gym.domain.routine.RoutineRules;
import io.github.thiagojosetj.gym.domain.routine.WeeklyGoal;

public class RoutineMapperTest {

    @Test
    public void toReminderConfigHandlesNullTimeAndClampsLeadMinutes() {
        RoutineEntity nullTimeAndNegativeLead = new RoutineEntity();
        nullTimeAndNegativeLead.reminderEnabled = true;
        nullTimeAndNegativeLead.reminderTime = null;
        nullTimeAndNegativeLead.reminderLeadMinutes = -10;

        RoutineReminderConfig cfg1 = RoutineMapper.toReminderConfig(nullTimeAndNegativeLead);
        assertEquals(LocalTime.of(7, 0), cfg1.reminderTime());
        assertEquals(0, cfg1.leadMinutes());

        RoutineEntity badTimeAndExcessiveLead = new RoutineEntity();
        badTimeAndExcessiveLead.reminderEnabled = true;
        badTimeAndExcessiveLead.reminderTime = "not-a-time";
        badTimeAndExcessiveLead.reminderLeadMinutes = RoutineRules.MAX_REMINDER_LEAD_MINUTES + 500;

        RoutineReminderConfig cfg2 = RoutineMapper.toReminderConfig(badTimeAndExcessiveLead);
        assertEquals(LocalTime.of(7, 0), cfg2.reminderTime());
        assertEquals(RoutineRules.MAX_REMINDER_LEAD_MINUTES, cfg2.leadMinutes());
    }

    @Test
    public void toWeeklyGoalReturnsNullInsteadOfThrowingOnCorruptPersistedRows() {
        GoalEntity invalidDate = new GoalEntity();
        invalidDate.id = "g-1";
        invalidDate.kind = GoalKind.SESSIONS_PER_WEEK;
        invalidDate.target = 3;
        invalidDate.startsOn = "invalid-date";
        assertNull(RoutineMapper.toWeeklyGoal(invalidDate));

        GoalEntity invertedDates = new GoalEntity();
        invertedDates.id = "g-2";
        invertedDates.kind = GoalKind.SESSIONS_PER_WEEK;
        invertedDates.target = 3;
        invertedDates.startsOn = "2026-09-21";
        invertedDates.endsOn = "2026-09-01";
        assertNull(RoutineMapper.toWeeklyGoal(invertedDates));

        GoalEntity zeroTarget = new GoalEntity();
        zeroTarget.id = "g-3";
        zeroTarget.kind = GoalKind.SESSIONS_PER_WEEK;
        zeroTarget.target = 0;
        zeroTarget.startsOn = "2026-09-21";
        assertNull(RoutineMapper.toWeeklyGoal(zeroTarget));

        GoalEntity valid = new GoalEntity();
        valid.id = "g-4";
        valid.kind = GoalKind.SESSIONS_PER_WEEK;
        valid.target = 4;
        valid.startsOn = "2026-09-21";
        valid.endsOn = "2026-10-21";
        WeeklyGoal mapped = RoutineMapper.toWeeklyGoal(valid);
        assertNotNull(mapped);
        assertEquals(4, mapped.targetSessionsPerWeek());
        assertEquals(LocalDate.of(2026, 9, 21), mapped.startsOn());
    }

    @Test
    public void toAdjustmentsSkipsCorruptPersistedRowsWhilePreservingValidOnes() {
        RoutineAdjustmentEntity badShift = new RoutineAdjustmentEntity();
        badShift.id = "adj-bad-shift";
        badShift.kind = RoutineAdjustment.Kind.SHIFT;
        badShift.effectiveDate = "2026-09-21";
        badShift.days = 0;
        badShift.createdAt = 100L;

        RoutineAdjustmentEntity nullKind = new RoutineAdjustmentEntity();
        nullKind.id = "adj-null-kind";
        nullKind.kind = null;
        nullKind.effectiveDate = "2026-09-21";
        nullKind.createdAt = 200L;

        RoutineAdjustmentEntity validSkip = new RoutineAdjustmentEntity();
        validSkip.id = "adj-valid-skip";
        validSkip.kind = RoutineAdjustment.Kind.SKIP;
        validSkip.effectiveDate = "2026-09-22";
        validSkip.days = 0;
        validSkip.createdAt = 300L;

        List<RoutineAdjustment> adjustments = RoutineMapper.toAdjustments(
                Arrays.asList(badShift, nullKind, validSkip));
        assertEquals(1, adjustments.size());
        assertEquals("adj-valid-skip", adjustments.get(0).id());
        assertEquals(RoutineAdjustment.Kind.SKIP, adjustments.get(0).kind());
    }

    @Test
    public void toRoutineRejectsNullAnchorDateWithIllegalArgumentException() {
        RoutineEntity corrupt = new RoutineEntity();
        corrupt.id = "r-null-date";
        corrupt.name = "Sem data";
        corrupt.anchorDate = null;

        assertThrows(IllegalArgumentException.class,
                () -> RoutineMapper.toRoutine(corrupt, Collections.emptyList()));
    }
}
