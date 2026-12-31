package io.github.thiagojosetj.gym.domain.progress;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import org.junit.Test;

import io.github.thiagojosetj.gym.domain.model.WeightUnit;

public class BodyCompositionMetricTest {
    private static final Locale PT = new Locale("pt", "BR");

    @Test public void roundedAxisLabelsAreNotMeasurements() {
        BodyCompositionMetric percent = BodyCompositionMetric.all().stream()
                .filter(metric -> metric.code().equals("FAT_PERCENT")).findFirst().get();
        assertEquals("-0,01", percent.formatAxisTick(-1, WeightUnit.KILOGRAM, PT));
        assertEquals("100,01", percent.formatAxisTick(10001, WeightUnit.KILOGRAM, PT));
        assertThrows(IllegalArgumentException.class,
                () -> BodyCompositionMetric.format("FAT_PERCENT", 10001, WeightUnit.KILOGRAM, PT));
    }

    @Test public void optionalMeasurementsUseOnlyKnownUnitsAndBounds() {
        Map<String, Long> values = new HashMap<>();
        values.put("WEIGHT", 82_500L);
        values.put("FAT_PERCENT", 2350L);
        values.put("VISCERAL_INDEX", 0L);
        BodyCompositionMetric.validate(values);
        assertThrows(IllegalArgumentException.class, () -> BodyCompositionMetric.validate(Collections.emptyMap()));
        for (String code : new String[]{"WEIGHT", "FAT_MASS", "FAT_PERCENT", "UNKNOWN"}) {
            assertThrows(IllegalArgumentException.class, () -> BodyCompositionMetric.validate(
                    Collections.singletonMap(code, -1L)));
        }
        assertThrows(IllegalArgumentException.class, () -> BodyCompositionMetric.validate(
                Collections.singletonMap("WEIGHT", 0L)));
        assertThrows(IllegalArgumentException.class, () -> BodyCompositionMetric.validate(
                Collections.singletonMap("WATER_PERCENT", 10_001L)));
        assertThrows(IllegalArgumentException.class, () -> BodyCompositionMetric.validate(
                Collections.singletonMap("FAT_MASS", 1_000_001L)));
        assertThrows(UnsupportedOperationException.class, () -> BodyCompositionMetric.all().clear());
    }

    @Test public void decimalInputAndDisplayPreserveStoredPrecision() {
        WeightUnit kg = WeightUnit.KILOGRAM;
        assertEquals(82_500L, BodyCompositionMetric.parse("WEIGHT", "82,5", kg, PT));
        assertEquals(2350L, BodyCompositionMetric.parse("FAT_PERCENT", "23.50", kg, PT));
        assertEquals("23,5", BodyCompositionMetric.format("FAT_PERCENT", 2350, kg, PT));
        for (WeightUnit unit : WeightUnit.values()) {
            String formatted = BodyCompositionMetric.format("WEIGHT", 82_543, unit, PT);
            assertEquals(82_543L, BodyCompositionMetric.parse("WEIGHT", formatted, unit, PT));
        }
        assertThrows(IllegalArgumentException.class, () -> BodyCompositionMetric.parse("WEIGHT", "1,0001", kg, PT));
        assertThrows(IllegalArgumentException.class, () -> BodyCompositionMetric.parse("FAT_PERCENT", "1,001", kg, PT));
        assertThrows(IllegalArgumentException.class, () -> BodyCompositionMetric.parse("VISCERAL_INDEX", "1,5", kg, PT));
        assertThrows(IllegalArgumentException.class, () -> BodyCompositionMetric.parse("VISCERAL_INDEX", "999999999999999999999999", kg, PT));
        assertThrows(IllegalArgumentException.class, () -> BodyCompositionMetric.parse("WEIGHT", "1.000,5", kg, PT));
    }

    @Test public void indexFitsExactlyInSqliteRealAndInputHasBoundedLength() {
        WeightUnit kg = WeightUnit.KILOGRAM;
        assertEquals(9_007_199_254_740_991L, BodyCompositionMetric.parse(
                "VISCERAL_INDEX", "9007199254740991", kg, PT));
        assertThrows(IllegalArgumentException.class, () -> BodyCompositionMetric.parse(
                "VISCERAL_INDEX", "9007199254740992", kg, PT));
        assertThrows(IllegalArgumentException.class, () -> BodyCompositionMetric.validate(
                Collections.singletonMap("VISCERAL_INDEX", Long.MAX_VALUE)));
        assertThrows(IllegalArgumentException.class, () -> BodyCompositionMetric.parse(
                "WEIGHT", "1e999999999", kg, PT));
        assertThrows(IllegalArgumentException.class, () -> BodyCompositionMetric.parse(
                "WEIGHT", "0000000000000000000000000000000000000001", kg, PT));
    }
}
