package io.github.thiagojosetj.gym.data.repository;

import androidx.annotation.Nullable;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.thiagojosetj.gym.data.local.entity.GoalEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineAdjustmentEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineSlotEntity;
import io.github.thiagojosetj.gym.data.local.row.RoutineSessionRow;
import io.github.thiagojosetj.gym.domain.routine.Routine;
import io.github.thiagojosetj.gym.domain.routine.RoutineAdjustment;
import io.github.thiagojosetj.gym.domain.routine.RoutineReminderConfig;
import io.github.thiagojosetj.gym.domain.routine.RoutineRules;
import io.github.thiagojosetj.gym.domain.routine.RoutineSession;
import io.github.thiagojosetj.gym.domain.routine.RoutineSlot;
import io.github.thiagojosetj.gym.domain.routine.WeeklyGoal;

/**
 * Pure translation between Room entities/rows and {@code domain.routine} value objects.
 */
public final class RoutineMapper {

    private static final LocalTime DEFAULT_REMINDER_TIME = LocalTime.of(7, 0);

    private RoutineMapper() {
    }

    public static Routine toRoutine(RoutineEntity entity, List<RoutineSlotEntity> slotEntities) {
        if (entity == null || entity.anchorDate == null) {
            throw new IllegalArgumentException("Routine entity or anchorDate is null");
        }
        List<RoutineSlot> slots = new ArrayList<>(slotEntities == null ? 0 : slotEntities.size());
        if (slotEntities != null) {
            for (RoutineSlotEntity slot : slotEntities) {
                if (slot.templateId == null) {
                    slots.add(RoutineSlot.rest(slot.dayIndex, slot.label));
                } else {
                    slots.add(RoutineSlot.workout(slot.dayIndex, slot.templateId, slot.label));
                }
            }
        }
        return new Routine(
                entity.id,
                entity.name,
                entity.kind,
                LocalDate.parse(entity.anchorDate),
                slots);
    }

    public static RoutineReminderConfig toReminderConfig(RoutineEntity entity) {
        LocalTime time = DEFAULT_REMINDER_TIME;
        if (entity.reminderTime != null) {
            try {
                time = LocalTime.parse(entity.reminderTime);
            } catch (DateTimeParseException ignored) {
                time = DEFAULT_REMINDER_TIME;
            }
        }
        int lead = Math.min(RoutineRules.MAX_REMINDER_LEAD_MINUTES,
                Math.max(0, entity.reminderLeadMinutes));
        return new RoutineReminderConfig(entity.reminderEnabled, time, lead);
    }

    public static List<RoutineAdjustment> toAdjustments(List<RoutineAdjustmentEntity> rows) {
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyList();
        }
        List<RoutineAdjustment> result = new ArrayList<>(rows.size());
        for (RoutineAdjustmentEntity row : rows) {
            if (row == null || row.kind == null) {
                continue;
            }
            LocalDate effectiveDate = parseDateOrNull(row.effectiveDate);
            if (effectiveDate == null) {
                continue;
            }
            try {
                result.add(new RoutineAdjustment(
                        row.id,
                        row.kind,
                        effectiveDate,
                        row.days,
                        row.templateId,
                        row.sessionId,
                        row.createdAt));
            } catch (IllegalArgumentException ignored) {
                // Skip corrupt persisted adjustment instead of crashing the schedule.
            }
        }
        return Collections.unmodifiableList(result);
    }

    public static List<RoutineSession> toSessions(List<RoutineSessionRow> rows) {
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyList();
        }
        List<RoutineSession> result = new ArrayList<>(rows.size());
        for (RoutineSessionRow row : rows) {
            LocalDate localDate = parseDateOrNull(row.localDate);
            if (localDate == null) {
                continue;
            }
            LocalDate routineDate = parseDateOrNull(row.routineDate);
            String routineId = routineDate == null ? null : row.routineId;
            result.add(new RoutineSession(
                    row.sessionId,
                    localDate,
                    row.templateId,
                    routineId,
                    routineDate));
        }
        return Collections.unmodifiableList(result);
    }

    @Nullable
    public static WeeklyGoal toWeeklyGoal(@Nullable GoalEntity entity) {
        if (entity == null) {
            return null;
        }
        LocalDate startsOn = parseDateOrNull(entity.startsOn);
        if (startsOn == null) {
            return null;
        }
        try {
            return new WeeklyGoal(
                    entity.id,
                    entity.target,
                    startsOn,
                    parseDateOrNull(entity.endsOn));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    @Nullable
    static LocalDate parseDateOrNull(@Nullable String isoDate) {
        if (isoDate == null || isoDate.isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(isoDate);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
