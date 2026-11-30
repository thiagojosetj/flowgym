package io.github.thiagojosetj.gym.data.local.row;

import androidx.annotation.Nullable;

/** Minimal projection of a completed session consumed by {@code domain.routine}. */
public class RoutineSessionRow {
    public String sessionId;
    public String localDate;
    @Nullable
    public String templateId;
    @Nullable
    public String routineId;
    @Nullable
    public String routineDate;
}
