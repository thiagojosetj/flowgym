package io.github.thiagojosetj.gym.domain.body;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.EnumMap;
import java.util.Map;

public class BioimpedanceRulesTest {

    @Test
    public void acceptsEmptyOrValidPartialMetricsAndRejectsOutOfRangeValues() {
        assertTrue(BioimpedanceRules.validateInvalid(null).isEmpty());

        Map<BioimpedanceMetric, Double> valid = new EnumMap<>(BioimpedanceMetric.class);
        valid.put(BioimpedanceMetric.BODY_FAT_PERCENT, 16.5);
        valid.put(BioimpedanceMetric.MUSCLE_MASS_GRAMS, 38_500.0);
        valid.put(BioimpedanceMetric.VISCERAL_FAT, 6.0);
        assertTrue(BioimpedanceRules.validateInvalid(valid).isEmpty());

        Map<BioimpedanceMetric, Double> invalid = new EnumMap<>(BioimpedanceMetric.class);
        invalid.put(BioimpedanceMetric.BODY_FAT_PERCENT, 95.0);
        invalid.put(BioimpedanceMetric.WATER_PERCENT, 5.0);
        invalid.put(BioimpedanceMetric.VISCERAL_FAT, 80.0);
        Map<BioimpedanceMetric, Boolean> errors = BioimpedanceRules.validateInvalid(invalid);
        assertTrue(errors.containsKey(BioimpedanceMetric.BODY_FAT_PERCENT));
        assertTrue(errors.containsKey(BioimpedanceMetric.WATER_PERCENT));
        assertTrue(errors.containsKey(BioimpedanceMetric.VISCERAL_FAT));
        assertFalse(BioimpedanceRules.isValid(BioimpedanceMetric.BODY_FAT_PERCENT, Double.NaN));
    }
}
