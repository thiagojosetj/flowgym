package io.github.thiagojosetj.gym.data.local.row;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.progress.PersonalRecordType;

/** Persisted PR milestone joined with the session day and snapshot exercise name. */
public class PersonalRecordRow {

    @NonNull
    public String id = "";

    @NonNull
    public String exerciseId = "";

    @NonNull
    public String exerciseName = "";

    @NonNull
    public PersonalRecordType recordType = PersonalRecordType.MAX_WEIGHT;

    public long value;

    @Nullable
    public Long weightGrams;

    @Nullable
    public Integer reps;

    @NonNull
    public LoadBasis loadBasis = LoadBasis.TOTAL;

    @NonNull
    public String sessionId = "";

    @Nullable
    public String setLogId;

    @NonNull
    public String localDate = "";

    public long achievedAt;

    public boolean isBaseline;
}
