package io.github.thiagojosetj.gym.domain.session;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.Collections;

import io.github.thiagojosetj.gym.domain.model.RepRange;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;

public class LoggedSetTest {

    @Test
    public void prefillEnabledSuggestsPreviousBeforePlan() {
        SetValues previous = new SetValues(Weight.of(50, WeightUnit.KILOGRAM), 10, null, null, null);
        LoggedSet set = set(RepRange.between(8, 10), Weight.of(40, WeightUnit.KILOGRAM), SetValues.EMPTY, previous);

        assertEquals(previous, set.suggestion(true));
    }

    @Test
    public void prefillDisabledIgnoresPreviousAndUsesOnlyFixedPlanWithoutInventingRange() {
        SetValues previous = new SetValues(Weight.of(50, WeightUnit.KILOGRAM), 10, null, null, null);
        LoggedSet ranged = set(RepRange.between(8, 10), Weight.of(40, WeightUnit.KILOGRAM), SetValues.EMPTY, previous);

        SetValues rangedSuggestion = ranged.suggestion(false);
        assertEquals(Weight.of(40, WeightUnit.KILOGRAM), rangedSuggestion.weight());
        assertNull("a planned range must never invent a repetition count", rangedSuggestion.reps());

        LoggedSet fixed = set(RepRange.exactly(12), Weight.of(40, WeightUnit.KILOGRAM), SetValues.EMPTY, previous);
        SetValues fixedSuggestion = fixed.suggestion(false);
        assertEquals(Weight.of(40, WeightUnit.KILOGRAM), fixedSuggestion.weight());
        assertEquals(Integer.valueOf(12), fixedSuggestion.reps());
    }

    @Test
    public void typedValuesAreNeverOverwrittenRegardlessOfPrefillSetting() {
        SetValues typed = new SetValues(Weight.of(45, WeightUnit.KILOGRAM), 9, null, null, null);
        SetValues previous = new SetValues(Weight.of(50, WeightUnit.KILOGRAM), 10, null, null, null);
        LoggedSet set = set(RepRange.exactly(12), Weight.of(40, WeightUnit.KILOGRAM), typed, previous);

        assertEquals(typed, set.suggestion(true));
        assertEquals(typed, set.suggestion(false));
    }

    private static LoggedSet set(RepRange plannedReps, Weight plannedWeight, SetValues values, SetValues previous) {
        return new LoggedSet("s1", 0, 1, null, null, true, plannedReps, plannedWeight, null, 90,
                values, SetStatus.PENDING, null, null, previous, Collections.emptyList());
    }
}
