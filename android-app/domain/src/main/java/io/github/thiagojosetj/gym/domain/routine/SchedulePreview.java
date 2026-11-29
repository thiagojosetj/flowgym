package io.github.thiagojosetj.gym.domain.routine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Before/after calendar preview shown before confirming a routine adjustment (PRODUCT_SPEC §12.2).
 */
public record SchedulePreview(List<PlannedDay> before, List<PlannedDay> after) {

    public SchedulePreview {
        Objects.requireNonNull(before, "before is required");
        Objects.requireNonNull(after, "after is required");
        before = Collections.unmodifiableList(new ArrayList<>(before));
        after = Collections.unmodifiableList(new ArrayList<>(after));
    }

    public boolean hasChanges() {
        return !before.equals(after);
    }
}
