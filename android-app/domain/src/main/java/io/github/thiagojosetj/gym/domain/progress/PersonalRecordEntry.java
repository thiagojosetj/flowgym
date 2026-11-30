package io.github.thiagojosetj.gym.domain.progress;

import java.util.Objects;

import io.github.thiagojosetj.gym.domain.model.LoadBasis;

/**
 * One persisted or derived personal-record milestone (PRODUCT_SPEC §10, DATABASE.md §3).
 *
 * <p>First occurrences of a record category carry {@code isBaseline == true} so screens never
 * celebrate merely showing up. Ties never produce an entry.
 *
 * @param value       grams for weight/volume records, or repetition count for
 *                    {@link PersonalRecordType#MAX_REPS_AT_WEIGHT}
 * @param weightGrams exact typed load in grams for {@link PersonalRecordType#MAX_REPS_AT_WEIGHT},
 *                    or {@code null} for other types
 * @param reps        repetitions associated with the record (the winning set's reps for
 *                    {@link PersonalRecordType#MAX_WEIGHT}, {@link PersonalRecordType#MAX_REPS_AT_WEIGHT},
 *                    or {@link PersonalRecordType#MAX_SET_VOLUME}; {@code null} for
 *                    {@link PersonalRecordType#MAX_SESSION_VOLUME})
 * @param loadBasis   snapshot load basis of the set that produced this record; preserved so
 *                    {@code 20 kg/halter} and {@code 20 kg} remain distinct claims
 */
public record PersonalRecordEntry(
        String id,
        String exerciseId,
        String exerciseName,
        PersonalRecordType recordType,
        long value,
        Long weightGrams,
        Integer reps,
        LoadBasis loadBasis,
        String sessionId,
        String setLogId,
        String localDate,
        long achievedAt,
        boolean isBaseline) {

    public PersonalRecordEntry {
        Objects.requireNonNull(exerciseId, "exerciseId is required");
        Objects.requireNonNull(recordType, "recordType is required");
        Objects.requireNonNull(sessionId, "sessionId is required");
        if (exerciseName == null) {
            exerciseName = "";
        }
        if (loadBasis == null) {
            loadBasis = LoadBasis.TOTAL;
        }
    }

    /**
     * True when the displayed load of this record was recorded per implement (PRODUCT_SPEC §6.4).
     * Volume records sum effective load, so "per implement" never applies to them.
     */
    public boolean isLoadPerImplement() {
        return loadBasis == LoadBasis.PER_IMPLEMENT
                && (recordType == PersonalRecordType.MAX_WEIGHT
                || recordType == PersonalRecordType.MAX_REPS_AT_WEIGHT);
    }

    /** True when this entry beat a previous record rather than establishing the first baseline. */
    public boolean isAchievement() {
        return !isBaseline;
    }
}
