package io.github.thiagojosetj.gym.data.local.row;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** One body weight row read from body_measurement + body_metric_value + body_metric_definition. */
public class BodyWeightRow {

    @NonNull
    public String id = "";

    @NonNull
    public String localDate = "";

    public long measuredAt;

    @Nullable
    public String notes;

    public double value;
}
