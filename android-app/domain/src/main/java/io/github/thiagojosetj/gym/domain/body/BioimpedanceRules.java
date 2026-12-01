package io.github.thiagojosetj.gym.domain.body;

import java.util.EnumMap;
import java.util.Map;

/**
 * Validation rules for optional bioimpedance metrics (PRODUCT_SPEC §15). Missing values are always
 * valid because scales report different subsets of metrics.
 */
public final class BioimpedanceRules {

    private BioimpedanceRules() {
    }

    /** Returns metrics whose values fail finite or plausible biological range checks. */
    public static Map<BioimpedanceMetric, Boolean> validateInvalid(
            Map<BioimpedanceMetric, Double> values) {
        Map<BioimpedanceMetric, Boolean> invalid = new EnumMap<>(BioimpedanceMetric.class);
        if (values == null || values.isEmpty()) {
            return invalid;
        }
        for (Map.Entry<BioimpedanceMetric, Double> entry : values.entrySet()) {
            BioimpedanceMetric metric = entry.getKey();
            Double value = entry.getValue();
            if (metric == null || value == null) {
                continue;
            }
            if (!isValid(metric, value)) {
                invalid.put(metric, Boolean.TRUE);
            }
        }
        return invalid;
    }

    public static boolean isValid(BioimpedanceMetric metric, double value) {
        return metric != null
                && !Double.isNaN(value)
                && !Double.isInfinite(value)
                && value >= metric.minValue()
                && value <= metric.maxValue();
    }
}
