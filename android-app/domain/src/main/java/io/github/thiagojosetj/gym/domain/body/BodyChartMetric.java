package io.github.thiagojosetj.gym.domain.body;

/**
 * Selectable body measurement metric for trend charts (PRODUCT_SPEC PRG-05 & §15).
 *
 * <p>Mass metrics are plotted in whole grams (ADR-0008), while percentage and visceral fat level
 * metrics are scaled by {@link #TENTHS_SCALE} so {@link Long} plot coordinates preserve 0.1
 * resolution without inventing or rounding away tenths.
 */
public enum BodyChartMetric {

    BODY_WEIGHT(null),
    BODY_FAT_PERCENT(BioimpedanceMetric.BODY_FAT_PERCENT),
    MUSCLE_MASS_GRAMS(BioimpedanceMetric.MUSCLE_MASS_GRAMS),
    LEAN_MASS_GRAMS(BioimpedanceMetric.LEAN_MASS_GRAMS),
    FAT_MASS_GRAMS(BioimpedanceMetric.FAT_MASS_GRAMS),
    WATER_PERCENT(BioimpedanceMetric.WATER_PERCENT),
    VISCERAL_FAT(BioimpedanceMetric.VISCERAL_FAT);

    public static final int TENTHS_SCALE = 10;

    private final BioimpedanceMetric bioimpedanceMetric;

    BodyChartMetric(BioimpedanceMetric bioimpedanceMetric) {
        this.bioimpedanceMetric = bioimpedanceMetric;
    }

    public BioimpedanceMetric bioimpedanceMetric() {
        return bioimpedanceMetric;
    }

    public boolean isMassInGrams() {
        return this == BODY_WEIGHT || bioimpedanceMetric.isMassInGrams();
    }

    public boolean isPercent() {
        return bioimpedanceMetric != null && "%".equals(bioimpedanceMetric.storageUnit());
    }

    public boolean isLevel() {
        return this == VISCERAL_FAT;
    }

    public static BodyChartMetric fromBioimpedance(BioimpedanceMetric metric) {
        if (metric == null) {
            return BODY_WEIGHT;
        }
        return switch (metric) {
            case BODY_FAT_PERCENT -> BODY_FAT_PERCENT;
            case MUSCLE_MASS_GRAMS -> MUSCLE_MASS_GRAMS;
            case LEAN_MASS_GRAMS -> LEAN_MASS_GRAMS;
            case FAT_MASS_GRAMS -> FAT_MASS_GRAMS;
            case WATER_PERCENT -> WATER_PERCENT;
            case VISCERAL_FAT -> VISCERAL_FAT;
        };
    }

    /**
     * Extracts the plot coordinate for {@code entry}, or {@code null} when this optional metric
     * was not recorded on that entry (never substituting zero).
     */
    public Long extractPlotValue(BodyWeightEntry entry) {
        if (entry == null) {
            return null;
        }
        if (this == BODY_WEIGHT) {
            return entry.weightGrams();
        }
        Double raw = entry.bioimpedance().get(bioimpedanceMetric);
        if (raw == null) {
            return null;
        }
        return isMassInGrams() ? Math.round(raw) : Math.round(raw * TENTHS_SCALE);
    }

    /** Converts a plot coordinate back to storage units (grams, %, or visceral fat level). */
    public double fromPlotValue(long plotValue) {
        return isMassInGrams() ? (double) plotValue : ((double) plotValue) / TENTHS_SCALE;
    }
}
