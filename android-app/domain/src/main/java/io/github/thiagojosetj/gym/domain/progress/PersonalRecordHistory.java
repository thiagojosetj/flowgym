package io.github.thiagojosetj.gym.domain.progress;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.domain.session.LoggedSet;
import io.github.thiagojosetj.gym.domain.session.SessionExercise;
import io.github.thiagojosetj.gym.domain.session.SessionVolume;

/**
 * Derives the full chronological personal-record history of one exercise (PRODUCT_SPEC §10).
 *
 * <p>Every PR row in the database is derived from completed, non-deleted sessions by this single
 * algorithm so recording on finish and recalculating after session deletion can never diverge.
 */
public final class PersonalRecordHistory {

    private record LoadKey(long grams, LoadBasis loadBasis) {
    }

    private record WeightCandidate(
            long grams,
            int reps,
            LoadBasis loadBasis,
            String setLogId,
            String exerciseName,
            long achievedAt) {
    }

    private record RepsCandidate(
            int reps,
            String setLogId,
            String exerciseName,
            long achievedAt) {
    }

    private record SetVolumeCandidate(
            long volumeGrams,
            int reps,
            String setLogId,
            String exerciseName,
            long achievedAt) {
    }

    private PersonalRecordHistory() {
    }

    /**
     * Walks all appearances of one exercise in oldest-first session order and emits each baseline
     * and each strictly-better milestone.
     *
     * @param appearances completed sessions of the exercise, ordered oldest-first
     */
    public static List<PersonalRecordEntry> of(List<ExerciseAppearance> appearances) {
        if (appearances == null || appearances.isEmpty()) {
            return Collections.emptyList();
        }

        Long bestWeight = null;
        Long bestSetVolume = null;
        Long bestSessionVolume = null;
        Map<LoadKey, Integer> bestRepsByLoad = new LinkedHashMap<>();

        List<PersonalRecordEntry> entries = new ArrayList<>();
        int index = 0;
        while (index < appearances.size()) {
            ExerciseAppearance first = appearances.get(index);
            String sessionId = first.sessionId();
            String localDate = first.localDate();
            long sessionEndedAt = Math.max(first.startedAt(), first.endedAt());
            String exerciseId = first.exercise().exerciseId();
            String fallbackName = first.exercise().name();

            WeightCandidate sessionBestWeight = null;
            SetVolumeCandidate sessionBestSetVolume = null;
            Map<LoadKey, RepsCandidate> sessionBestReps = new LinkedHashMap<>();
            long sessionVolume = 0L;

            while (index < appearances.size()
                    && appearances.get(index).sessionId().equals(sessionId)) {
                ExerciseAppearance appearance = appearances.get(index);
                sessionEndedAt = Math.max(sessionEndedAt,
                        Math.max(appearance.startedAt(), appearance.endedAt()));
                SessionExercise exercise = appearance.exercise();
                boolean usesWeight = exercise.trackingType().usesWeight();

                for (LoggedSet set : exercise.sets()) {
                    if (!set.isCompleted() || set.isWarmUp()) {
                        continue;
                    }

                    if (usesWeight) {
                        sessionBestWeight = pickHeavierWeight(sessionBestWeight, exercise, set,
                                sessionEndedAt);
                        for (LoggedSet segment : set.segments()) {
                            if (segment.isCompleted()) {
                                sessionBestWeight = pickHeavierWeight(sessionBestWeight, exercise,
                                        segment, sessionEndedAt);
                            }
                        }

                        Integer setReps = exercise.totalRepsOf(set);
                        Weight setWeight = set.values().weight();
                        if (setWeight != null && setReps != null && setReps >= 1) {
                            LoadKey key = new LoadKey(setWeight.grams(), exercise.loadBasis());
                            long achievedAt = set.completedAt() != null
                                    ? set.completedAt() : sessionEndedAt;
                            RepsCandidate existing = sessionBestReps.get(key);
                            if (existing == null || setReps > existing.reps()) {
                                sessionBestReps.put(key, new RepsCandidate(
                                        setReps, set.id(), exercise.name(), achievedAt));
                            }
                        }
                    }

                    SessionVolume.Totals setTotals = SessionVolume.ofSet(exercise, set);
                    if (setTotals.loadGrams() > 0L) {
                        long achievedAt = set.completedAt() != null
                                ? set.completedAt() : sessionEndedAt;
                        if (sessionBestSetVolume == null
                                || setTotals.loadGrams() > sessionBestSetVolume.volumeGrams()) {
                            sessionBestSetVolume = new SetVolumeCandidate(
                                    setTotals.loadGrams(), setTotals.totalReps(), set.id(),
                                    exercise.name(), achievedAt);
                        }
                        sessionVolume += setTotals.loadGrams();
                    }
                }
                index++;
            }

            if (sessionBestWeight != null
                    && (bestWeight == null || sessionBestWeight.grams() > bestWeight)) {
                boolean baseline = bestWeight == null;
                bestWeight = sessionBestWeight.grams();
                entries.add(new PersonalRecordEntry(
                        syntheticId(sessionId, PersonalRecordType.MAX_WEIGHT, null),
                        exerciseId,
                        sessionBestWeight.exerciseName(),
                        PersonalRecordType.MAX_WEIGHT,
                        sessionBestWeight.grams(),
                        null,
                        sessionBestWeight.reps(),
                        sessionBestWeight.loadBasis(),
                        sessionId,
                        sessionBestWeight.setLogId(),
                        localDate,
                        sessionBestWeight.achievedAt(),
                        baseline));
            }

            if (sessionBestSetVolume != null
                    && (bestSetVolume == null
                    || sessionBestSetVolume.volumeGrams() > bestSetVolume)) {
                boolean baseline = bestSetVolume == null;
                bestSetVolume = sessionBestSetVolume.volumeGrams();
                entries.add(new PersonalRecordEntry(
                        syntheticId(sessionId, PersonalRecordType.MAX_SET_VOLUME, null),
                        exerciseId,
                        sessionBestSetVolume.exerciseName(),
                        PersonalRecordType.MAX_SET_VOLUME,
                        sessionBestSetVolume.volumeGrams(),
                        null,
                        sessionBestSetVolume.reps(),
                        LoadBasis.TOTAL,
                        sessionId,
                        sessionBestSetVolume.setLogId(),
                        localDate,
                        sessionBestSetVolume.achievedAt(),
                        baseline));
            }

            if (sessionVolume > 0L
                    && (bestSessionVolume == null || sessionVolume > bestSessionVolume)) {
                boolean baseline = bestSessionVolume == null;
                bestSessionVolume = sessionVolume;
                entries.add(new PersonalRecordEntry(
                        syntheticId(sessionId, PersonalRecordType.MAX_SESSION_VOLUME, null),
                        exerciseId,
                        fallbackName,
                        PersonalRecordType.MAX_SESSION_VOLUME,
                        sessionVolume,
                        null,
                        null,
                        LoadBasis.TOTAL,
                        sessionId,
                        null,
                        localDate,
                        sessionEndedAt,
                        baseline));
            }

            if (!sessionBestReps.isEmpty()) {
                List<LoadKey> keys = new ArrayList<>(sessionBestReps.keySet());
                keys.sort(Comparator.comparingLong(LoadKey::grams)
                        .thenComparing(key -> key.loadBasis() == LoadBasis.PER_IMPLEMENT)
                        .reversed());
                for (LoadKey key : keys) {
                    RepsCandidate candidate = sessionBestReps.get(key);
                    Integer previous = bestRepsByLoad.get(key);
                    if (previous == null || candidate.reps() > previous) {
                        boolean baseline = previous == null;
                        bestRepsByLoad.put(key, candidate.reps());
                        entries.add(new PersonalRecordEntry(
                                syntheticId(sessionId, PersonalRecordType.MAX_REPS_AT_WEIGHT, key),
                                exerciseId,
                                candidate.exerciseName(),
                                PersonalRecordType.MAX_REPS_AT_WEIGHT,
                                candidate.reps(),
                                key.grams(),
                                candidate.reps(),
                                key.loadBasis(),
                                sessionId,
                                candidate.setLogId(),
                                localDate,
                                candidate.achievedAt(),
                                baseline));
                    }
                }
            }
        }

        return Collections.unmodifiableList(entries);
    }

    private static WeightCandidate pickHeavierWeight(WeightCandidate current,
                                                     SessionExercise exercise,
                                                     LoggedSet candidateSet,
                                                     long fallbackAchievedAt) {
        Weight typed = candidateSet.values().weight();
        Integer reps = exercise.totalRepsOf(candidateSet);
        if (typed == null || reps == null || reps < 1) {
            return current;
        }
        if (current != null && typed.grams() <= current.grams()) {
            return current;
        }
        long achievedAt = candidateSet.completedAt() != null
                ? candidateSet.completedAt() : fallbackAchievedAt;
        return new WeightCandidate(
                typed.grams(),
                reps,
                exercise.loadBasis(),
                candidateSet.id(),
                exercise.name(),
                achievedAt);
    }

    private static String syntheticId(String sessionId, PersonalRecordType type, LoadKey key) {
        if (key == null) {
            return sessionId + ":" + type.name();
        }
        return sessionId + ":" + type.name() + ":" + key.grams() + ":" + key.loadBasis().name();
    }
}
