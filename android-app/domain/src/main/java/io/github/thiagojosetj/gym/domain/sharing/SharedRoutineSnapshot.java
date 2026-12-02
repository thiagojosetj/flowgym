package io.github.thiagojosetj.gym.domain.sharing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import io.github.thiagojosetj.gym.domain.routine.RoutineKind;
import io.github.thiagojosetj.gym.domain.routine.RoutineRules;

/**
 * Immutable whitelisted snapshot of a routine and its referenced workout templates
 * (PRODUCT_SPEC §14).
 *
 * <p>Compatible with Android API 28+ without core library desugaring.
 */
public record SharedRoutineSnapshot(
        String sourceRoutineId,
        String name,
        RoutineKind kind,
        List<SharedRoutineSlotSnapshot> slots,
        List<SharedTemplateSnapshot> templates) {

    public SharedRoutineSnapshot {
        if (sourceRoutineId != null) {
            String trimmed = sourceRoutineId.trim();
            sourceRoutineId = trimmed.isEmpty() ? null : trimmed;
        }
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("routine name is required");
        }
        name = name.trim();
        Objects.requireNonNull(kind, "kind is required");
        if (slots == null || slots.isEmpty()) {
            throw new IllegalArgumentException("slots must not be empty");
        }
        if (templates == null || templates.isEmpty()) {
            throw new IllegalArgumentException("templates must not be empty");
        }
        slots = Collections.unmodifiableList(new ArrayList<>(slots));
        templates = Collections.unmodifiableList(new ArrayList<>(templates));
        if (kind == RoutineKind.WEEKLY && slots.size() != RoutineRules.WEEKLY_DAYS) {
            throw new IllegalArgumentException("WEEKLY routine must have 7 slots");
        }
        if (kind == RoutineKind.CYCLE && slots.size() > RoutineRules.MAX_CYCLE_DAYS) {
            throw new IllegalArgumentException("CYCLE routine exceeds max days");
        }
        boolean hasWorkout = false;
        for (int i = 0; i < slots.size(); i++) {
            SharedRoutineSlotSnapshot slot = slots.get(i);
            if (slot.dayIndex() != i) {
                throw new IllegalArgumentException("slot dayIndex must be contiguous 0..N-1");
            }
            if (slot.templateIndex() != null) {
                if (slot.templateIndex() >= templates.size()) {
                    throw new IllegalArgumentException("slot templateIndex out of bounds");
                }
                hasWorkout = true;
            }
        }
        if (!hasWorkout) {
            throw new IllegalArgumentException("routine must contain at least one workout slot");
        }
    }
}
