package io.github.thiagojosetj.gym.domain.routine;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * A weekly or N-day cyclic training schedule anchored at {@code anchorDate} (PRODUCT_SPEC §12.1).
 */
public record Routine(
        String id,
        String name,
        RoutineKind kind,
        LocalDate anchorDate,
        List<RoutineSlot> slots) {

    public Routine {
        id = RoutineRules.requireNonEmpty(id, "id");
        name = RoutineRules.requireNonEmpty(name, "name");
        if (name.length() > RoutineRules.MAX_NAME_LENGTH) {
            throw new IllegalArgumentException(
                    "name exceeds " + RoutineRules.MAX_NAME_LENGTH + " chars");
        }
        Objects.requireNonNull(kind, "kind is required");
        Objects.requireNonNull(anchorDate, "anchorDate is required");
        if (slots == null || slots.isEmpty()) {
            throw new IllegalArgumentException("slots must not be empty");
        }
        List<RoutineSlot> sorted = new ArrayList<>(slots);
        for (RoutineSlot slot : sorted) {
            Objects.requireNonNull(slot, "slot must not be null");
        }
        sorted.sort(Comparator.comparingInt(RoutineSlot::dayIndex));
        validateSlots(kind, sorted);
        slots = Collections.unmodifiableList(sorted);
    }

    private static void validateSlots(RoutineKind kind, List<RoutineSlot> sorted) {
        int size = sorted.size();
        if (kind == RoutineKind.WEEKLY && size != RoutineRules.WEEKLY_DAYS) {
            throw new IllegalArgumentException(
                    "WEEKLY routine must have exactly 7 slots, got " + size);
        }
        if (kind == RoutineKind.CYCLE && size > RoutineRules.MAX_CYCLE_DAYS) {
            throw new IllegalArgumentException(
                    "CYCLE routine supports at most " + RoutineRules.MAX_CYCLE_DAYS + " slots");
        }
        boolean hasWorkout = false;
        for (int i = 0; i < size; i++) {
            RoutineSlot slot = sorted.get(i);
            if (slot.dayIndex() != i) {
                throw new IllegalArgumentException(
                        "slot dayIndex must be contiguous 0.." + (size - 1)
                                + ", expected " + i + " got " + slot.dayIndex());
            }
            if (slot.isWorkout()) {
                hasWorkout = true;
            }
        }
        if (!hasWorkout) {
            throw new IllegalArgumentException("routine must contain at least one workout slot");
        }
    }

    public int cycleLength() {
        return slots.size();
    }

    /**
     * Unadjusted planned slot for {@code date}, or {@code null} when {@code date} is before
     * {@link #anchorDate}. For {@link RoutineKind#WEEKLY}, {@code dayIndex == 0} is Monday.
     */
    public RoutineSlot baseSlotFor(LocalDate date) {
        Objects.requireNonNull(date, "date is required");
        if (date.isBefore(anchorDate)) {
            return null;
        }
        if (kind == RoutineKind.WEEKLY) {
            return slots.get(date.getDayOfWeek().getValue() - 1);
        }
        long elapsed = ChronoUnit.DAYS.between(anchorDate, date);
        int index = (int) Math.floorMod(elapsed, (long) slots.size());
        return slots.get(index);
    }
}
