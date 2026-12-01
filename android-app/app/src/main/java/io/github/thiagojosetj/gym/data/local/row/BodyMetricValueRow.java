package io.github.thiagojosetj.gym.data.local.row;

import androidx.annotation.NonNull;

/**
 * Projection of one non-weight metric value joined with its definition code (Phase 11 bioimpedance).
 */
public class BodyMetricValueRow {

    @NonNull
    public String measurementId = "";

    @NonNull
    public String metricCode = "";

    public double value;
}
