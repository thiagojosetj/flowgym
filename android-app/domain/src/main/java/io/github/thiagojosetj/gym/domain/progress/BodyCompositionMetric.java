package io.github.thiagojosetj.gym.domain.progress;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import io.github.thiagojosetj.gym.domain.model.WeightUnit;

/** A measured body metric. Values are stored in the unit named by the catalog. */
public record BodyCompositionMetric(String code, String name, String unit, int order) {
    private static final long MAX_GRAMS = 1_000_000L;
    private static final long MAX_EXACT_REAL_INTEGER = 9_007_199_254_740_991L;
    private static final BigDecimal POUND_GRAMS = new BigDecimal("453.59237");
    private static final List<BodyCompositionMetric> CATALOG = Collections.unmodifiableList(Arrays.asList(
            new BodyCompositionMetric("WEIGHT", "Peso", "g", 0),
            new BodyCompositionMetric("FAT_MASS", "Massa de gordura", "g", 1),
            new BodyCompositionMetric("MUSCLE_MASS", "Massa muscular", "g", 2),
            new BodyCompositionMetric("LEAN_MASS", "Massa magra", "g", 3),
            new BodyCompositionMetric("WATER_MASS", "Massa de água", "g", 4),
            new BodyCompositionMetric("FAT_PERCENT", "Gordura corporal", "bp", 5),
            new BodyCompositionMetric("WATER_PERCENT", "Água corporal", "bp", 6),
            new BodyCompositionMetric("VISCERAL_INDEX", "Índice visceral", "index", 7)));

    public static List<BodyCompositionMetric> all() {
        return CATALOG;
    }

    private static BodyCompositionMetric requireMetric(String code) {
        for (BodyCompositionMetric metric : CATALOG) {
            if (metric.code.equals(code)) return metric;
        }
        throw new IllegalArgumentException("Unknown metric: " + code);
    }

    public static void validate(Map<String, Long> values) {
        if (values == null || values.isEmpty()) throw new IllegalArgumentException("No measurements");
        for (Map.Entry<String, Long> entry : values.entrySet()) {
            validateValue(requireMetric(entry.getKey()), entry.getValue());
        }
    }

    private static void validateValue(BodyCompositionMetric metric, Long value) {
        if (value == null || value < 0 || (metric.code.equals("WEIGHT") && value == 0)
                || (metric.unit.equals("g") && value > MAX_GRAMS)
                || (metric.unit.equals("bp") && value > 10_000)
                || (metric.unit.equals("index") && value > MAX_EXACT_REAL_INTEGER)) {
            throw new IllegalArgumentException("Invalid value for " + metric.code);
        }
    }

    /**
     * Parses a decimal without grouping separators. Kilograms must be representable in grams.
     * Pounds are rounded to the nearest gram. Percentages use hundredths and indices are integers.
     */
    public static long parse(String code, String text, WeightUnit unit, Locale locale) {
        BodyCompositionMetric metric = requireMetric(code);
        Objects.requireNonNull(unit, "unit");
        Objects.requireNonNull(locale, "locale");
        String input = text == null ? "" : text.trim();
        if (input.length() > 32 || !input.matches("[0-9]+([.,][0-9]+)?")) {
            throw new IllegalArgumentException("Invalid number");
        }
        try {
            BigDecimal value = new BigDecimal(input.replace(',', '.'));
            if (metric.unit.equals("g")) {
                value = value.multiply(unit == WeightUnit.KILOGRAM
                        ? BigDecimal.valueOf(1000) : POUND_GRAMS);
                if (unit == WeightUnit.KILOGRAM) {
                    value = value.setScale(0, RoundingMode.UNNECESSARY);
                } else {
                    BigDecimal rounded = value.setScale(0, RoundingMode.HALF_UP);
                    if (value.signum() > 0 && rounded.signum() == 0) {
                        throw new IllegalArgumentException("Mass below one gram");
                    }
                    value = rounded;
                }
            } else if (metric.unit.equals("bp")) {
                value = value.movePointRight(2);
            }
            long stored = value.longValueExact();
            validateValue(metric, stored);
            return stored;
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("Value cannot be represented", e);
        }
    }

    /** Formats stored values in the selected unit, without grouping separators. */
    public static String format(String code, long value, WeightUnit unit, Locale locale) {
        BodyCompositionMetric metric = requireMetric(code);
        validateValue(metric, value);
        return metric.formatAxisTick(value, unit, locale);
    }

    /** Rounded axis boundaries may fall outside the valid measurement range, even below zero. */
    public String formatAxisTick(long value, WeightUnit unit, Locale locale) {
        Objects.requireNonNull(unit, "unit");
        Objects.requireNonNull(locale, "locale");
        BigDecimal display = BigDecimal.valueOf(value);
        int decimals = 0;
        if (this.unit.equals("g")) {
            display = display.divide(unit == WeightUnit.KILOGRAM
                    ? BigDecimal.valueOf(1000) : POUND_GRAMS, 3, RoundingMode.HALF_UP);
            decimals = 3;
        } else if (this.unit.equals("bp")) {
            display = display.movePointLeft(2);
            decimals = 2;
        }
        DecimalFormat formatter = new DecimalFormat("0", DecimalFormatSymbols.getInstance(locale));
        formatter.setGroupingUsed(false);
        formatter.setMaximumFractionDigits(decimals);
        return formatter.format(display);
    }
}
