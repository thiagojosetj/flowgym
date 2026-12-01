package io.github.thiagojosetj.gym.domain.body;

/**
 * Optional bioimpedance metrics supported on top of the v5 {@code body_metric_*} schema
 * (PRODUCT_SPEC §15, Phase 11). Values in mass metrics are stored in grams (ADR-0008).
 */
public enum BioimpedanceMetric {

    BODY_FAT_PERCENT("body_fat_pct", "%", 1.0d, 80.0d),
    MUSCLE_MASS_GRAMS("muscle_mass_g", "g", 5_000.0d, 150_000.0d),
    LEAN_MASS_GRAMS("lean_mass_g", "g", 10_000.0d, 200_000.0d),
    FAT_MASS_GRAMS("fat_mass_g", "g", 1_000.0d, 200_000.0d),
    WATER_PERCENT("water_pct", "%", 20.0d, 85.0d),
    VISCERAL_FAT("visceral_fat", "nível", 1.0d, 59.0d);

    private final String code;
    private final String storageUnit;
    private final double minValue;
    private final double maxValue;

    BioimpedanceMetric(String code, String storageUnit, double minValue, double maxValue) {
        this.code = code;
        this.storageUnit = storageUnit;
        this.minValue = minValue;
        this.maxValue = maxValue;
    }

    public String code() {
        return code;
    }

    public String storageUnit() {
        return storageUnit;
    }

    public boolean isMassInGrams() {
        return "g".equals(storageUnit);
    }

    public double minValue() {
        return minValue;
    }

    public double maxValue() {
        return maxValue;
    }

    public static BioimpedanceMetric fromCode(String code) {
        if (code == null) {
            return null;
        }
        for (BioimpedanceMetric metric : values()) {
            if (metric.code.equals(code)) {
                return metric;
            }
        }
        return null;
    }
}
