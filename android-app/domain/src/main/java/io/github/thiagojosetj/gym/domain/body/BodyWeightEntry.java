package io.github.thiagojosetj.gym.domain.body;

import java.time.LocalDate;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

import io.github.thiagojosetj.gym.domain.model.Weight;

/**
 * One recorded body measurement (PRODUCT_SPEC PRG-05 & §15 Bioimpedance).
 *
 * <p>{@code localDate} is the calendar day lived by the person; {@code weightGrams} is stored in
 * whole grams (ADR-0008). Optional {@code bioimpedance} metrics travel alongside body weight.
 */
public record BodyWeightEntry(String id, long weightGrams, LocalDate localDate, long measuredAt,
                              String notes, Map<BioimpedanceMetric, Double> bioimpedance) {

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
        if (bioimpedance == null || bioimpedance.isEmpty()) {
            bioimpedance = Collections.emptyMap();
        } else {
            EnumMap<BioimpedanceMetric, Double> copy = new EnumMap<>(BioimpedanceMetric.class);
            for (Map.Entry<BioimpedanceMetric, Double> entry : bioimpedance.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    copy.put(entry.getKey(), entry.getValue());
                }
            }
            bioimpedance = Collections.unmodifiableMap(copy);
        }
    }

    /** Backwards-compatible constructor with no optional bioimpedance metrics. */
    public BodyWeightEntry(String id, long weightGrams, LocalDate localDate, long measuredAt,
                           String notes) {
        this(id, weightGrams, localDate, measuredAt, notes, Collections.emptyMap());
    }

    public boolean hasBioimpedance() {
        return !bioimpedance.isEmpty();
    }

    public Weight weight() {
        return Weight.ofGrams(weightGrams);
    }
}
