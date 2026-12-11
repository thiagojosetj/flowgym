package io.github.thiagojosetj.gym.domain.sharing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

import org.junit.Test;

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
    }

    @Test
    public void rejectsNegativeMetricsAndInvertedRepRanges() {
        expectInvalid(() -> new SharedSetSnapshot(-1, 8, 10, null, null, null, null));
        expectInvalid(() -> new SharedSetSnapshot(0, -1, 10, null, null, null, null));
        expectInvalid(() -> new SharedSetSnapshot(0, 1, -1, null, null, null, null));
        expectInvalid(() -> new SharedSetSnapshot(0, 12, 8, null, null, null, null));
        expectInvalid(() -> new SharedSetSnapshot(0, 8, 10, -500L, null, null, null));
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
