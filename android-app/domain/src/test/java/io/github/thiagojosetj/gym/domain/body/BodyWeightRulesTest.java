package io.github.thiagojosetj.gym.domain.body;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Collections;

public class BodyWeightRulesTest {

    private static final LocalDate DAY = LocalDate.of(2026, 9, 21);

    @Test
    public void acceptsExactLowerAndUpperBounds() {
        assertTrue(BodyWeightRules.validate(BodyWeightRules.MIN_WEIGHT_GRAMS, DAY, null).isEmpty());
        assertTrue(BodyWeightRules.validate(BodyWeightRules.MAX_WEIGHT_GRAMS, DAY, "em jejum").isEmpty());
    }

    @Test
    public void rejectsMissingOrOutOfRangeWeight() {
        assertEquals(Collections.singletonList(BodyWeightRules.Error.WEIGHT_REQUIRED),
                BodyWeightRules.validate(null, DAY, null));
        assertEquals(Collections.singletonList(BodyWeightRules.Error.WEIGHT_OUT_OF_RANGE),
                BodyWeightRules.validate(BodyWeightRules.MIN_WEIGHT_GRAMS - 1L, DAY, null));
        assertEquals(Collections.singletonList(BodyWeightRules.Error.WEIGHT_OUT_OF_RANGE),
                BodyWeightRules.validate(BodyWeightRules.MAX_WEIGHT_GRAMS + 1L, DAY, null));
    }

    @Test
    public void rejectsMissingDateAndOverlongNotes() {
        assertEquals(Collections.singletonList(BodyWeightRules.Error.DATE_REQUIRED),
                BodyWeightRules.validate(75_000L, null, null));

        String exactLimit = "a".repeat(BodyWeightRules.MAX_NOTES_LENGTH);
        assertTrue(BodyWeightRules.validate(75_000L, DAY, exactLimit).isEmpty());

        String overLimit = "a".repeat(BodyWeightRules.MAX_NOTES_LENGTH + 1);
        assertEquals(Collections.singletonList(BodyWeightRules.Error.NOTES_TOO_LONG),
                BodyWeightRules.validate(75_000L, DAY, overLimit));
    }

    @Test
    public void normalizeNotesTurnsBlankIntoNullAndTrimsContent() {
        assertNull(BodyWeightRules.normalizeNotes(null));
        assertNull(BodyWeightRules.normalizeNotes("   \n\t "));
        assertEquals("ao acordar", BodyWeightRules.normalizeNotes("  ao acordar  "));
    }
}
