package io.github.thiagojosetj.gym.domain.progress;

import io.github.thiagojosetj.gym.domain.model.Weight;

/** A body weight as measured on the local day recorded at entry time. */
public record BodyWeightEntry(String id, long measuredAt, String localDate, Weight weight,
                              int offsetSeconds, boolean standalone) {
    public BodyWeightEntry(String id, long measuredAt, String localDate, Weight weight, int offsetSeconds) {
        this(id, measuredAt, localDate, weight, offsetSeconds, true);
    }

    public BodyWeightEntry {
        if (weight == null || weight.grams() <= 0) {
            throw new IllegalArgumentException("Body weight must be positive");
        }
    }
}
