package io.github.thiagojosetj.gym.domain.sharing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

import org.junit.Test;

import io.github.thiagojosetj.gym.domain.model.Weight;

public class SharedSetSnapshotTest {

    @Test
    public void acceptsZeroAndEqualBoundMetricsAndStripsWeightCleanly() {
        SharedSetSnapshot set = new SharedSetSnapshot(0, 8, 8, 0L, 0, 0, "  DS  ");
        assertEquals(0, set.position());
        assertEquals(Integer.valueOf(8), set.targetRepsMin());
        assertEquals(Integer.valueOf(8), set.targetRepsMax());
        assertEquals(Long.valueOf(0L), set.targetWeightGrams());
        assertEquals(Integer.valueOf(0), set.targetDurationSeconds());
        assertEquals(Integer.valueOf(0), set.restSeconds());
        assertEquals("DS", set.techniqueCode());

        SharedSetSnapshot stripped = set.withoutWeight();
        assertNull(stripped.targetWeightGrams());
        assertEquals(Integer.valueOf(8), stripped.targetRepsMin());
        assertEquals(Integer.valueOf(8), stripped.targetRepsMax());

        // Assisted bodyweight loads use negative grams down to -Weight.MAX_ABS_GRAMS
        SharedSetSnapshot assisted = new SharedSetSnapshot(0, 6, 10, -20_000L, null, 90, null);
        assertEquals(Long.valueOf(-20_000L), assisted.targetWeightGrams());
        SharedSetSnapshot minBound = new SharedSetSnapshot(0, 6, 10, -Weight.MAX_ABS_GRAMS, null, null, null);
        assertEquals(Long.valueOf(-Weight.MAX_ABS_GRAMS), minBound.targetWeightGrams());
        SharedSetSnapshot maxBound = new SharedSetSnapshot(0, 6, 10, Weight.MAX_ABS_GRAMS, null, null, null);
        assertEquals(Long.valueOf(Weight.MAX_ABS_GRAMS), maxBound.targetWeightGrams());
    }

    @Test
    public void rejectsOutOfRangeWeightsAndInvertedRepRanges() {
        expectInvalid(() -> new SharedSetSnapshot(-1, 8, 10, null, null, null, null));
        expectInvalid(() -> new SharedSetSnapshot(0, -1, 10, null, null, null, null));
        expectInvalid(() -> new SharedSetSnapshot(0, 1, -1, null, null, null, null));
        expectInvalid(() -> new SharedSetSnapshot(0, 12, 8, null, null, null, null));
        expectInvalid(() -> new SharedSetSnapshot(0, 8, 10, -Weight.MAX_ABS_GRAMS - 1L, null, null, null));
        expectInvalid(() -> new SharedSetSnapshot(0, 8, 10, Weight.MAX_ABS_GRAMS + 1L, null, null, null));
        expectInvalid(() -> new SharedSetSnapshot(0, 8, 10, null, -1, null, null));
        expectInvalid(() -> new SharedSetSnapshot(0, 8, 10, null, null, -1, null));
    }

    private static void expectInvalid(Runnable action) {
        try {
            action.run();
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            // Expected domain rejection.
        }
    }
}
