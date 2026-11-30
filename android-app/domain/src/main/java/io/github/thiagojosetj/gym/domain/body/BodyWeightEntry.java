package io.github.thiagojosetj.gym.domain.body;

import java.time.LocalDate;

import io.github.thiagojosetj.gym.domain.model.Weight;

/**
 * One recorded body weight measurement (PRODUCT_SPEC PRG-05).
 *
 * <p>{@code localDate} is the calendar day lived by the person; {@code weightGrams} is stored in
 * whole grams (ADR-0008).
 */
public record BodyWeightEntry(String id, long weightGrams, LocalDate localDate, long measuredAt,
                              String notes) {

    public BodyWeightEntry {
        if (id == null || id.trim().isEmpty()) {
            throw new IllegalArgumentException("BodyWeightEntry id is required");
        }
        if (weightGrams <= 0L) {
            throw new IllegalArgumentException("Body weight must be positive: " + weightGrams);
        }
        if (localDate == null) {
            throw new IllegalArgumentException("localDate is required");
        }
        notes = BodyWeightRules.normalizeNotes(notes);
    }

    public Weight weight() {
        return Weight.ofGrams(weightGrams);
    }
}
