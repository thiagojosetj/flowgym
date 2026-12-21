package io.github.thiagojosetj.gym.domain.progress;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.domain.session.LoggedSet;
import io.github.thiagojosetj.gym.domain.session.SessionExercise;
import io.github.thiagojosetj.gym.domain.session.SessionVolume;

/**
 * The personal records of one exercise (PRODUCT_SPEC section 10), computed from the history.
 *
 * <p>The timeline and current bests come from the same ordered workout snapshots. Multiple
 * blocks of one exercise in a workout compete together. Only the final best of each metric
 * is considered. Its first eligible value is a baseline, including each distinct load for
 * reps. A tie never displaces an earlier record.
 *
 * <p><b>Which sets count.</b> Warm-ups never (section 6.2: not results) and unperformed sets never.
 * Beyond that, section 10 parts company with section 9 on purpose: body-weight exercises are out
 * of LOAD VOLUME but their repetitions and their added load are real records, so they count for
 * {@link #maxLoad()} and {@link #repsAtLoad()} and not for the volume records.
 */
public record ExercisePersonalRecords(
        Record maxLoad,
        Record maxSetVolume,
        Record maxSessionVolume,
        List<RepsAtLoad> repsAtLoad,
        List<Change> history) {

    public enum Kind { MAX_LOAD, MAX_SET_VOLUME, MAX_SESSION_VOLUME, REPS_AT_LOAD }

    /** A baseline or a strict improvement after a session is complete. */
    public record Change(Kind kind, long value, Long loadGrams, boolean loadPerImplement,
                         String sessionId, String localDate, boolean isBaseline) {
    }

    public static final ExercisePersonalRecords NONE =
            new ExercisePersonalRecords(null, null, null, Collections.emptyList(),
                    Collections.emptyList());

    /**
     * @param value            grams, or a count, depending on which record this is
     * @param isBaseline       true for the first eligible result of this metric
     * @param loadPerImplement whether {@code value} is the weight of ONE implement (section 6.4).
     *                         Only {@link #maxLoad()} can be: the volume records are sums of
     *                         effective load, where "per implement" means nothing, and they carry
     *                         {@code false} so a screen prints them with no suffix
     */
    public record Record(long value, String sessionId, String localDate, boolean isBaseline,
                         boolean loadPerImplement) {
    }

    /**
     * The most repetitions done at one exact load (section 10: "comparada em gramas").
     *
     * <p>The load is the one the person TYPED - per dumbbell where that is how they log it - and
     * not the effective load section 9 multiplies for volume. "Maior carga" in section 10 is
     * explicitly per implement, and a record the app states in units the person never entered
     * would be a different claim from the one they made.
     */
    public record RepsAtLoad(long loadGrams, int reps, String sessionId, String localDate,
                             boolean isBaseline, boolean loadPerImplement) {
    }

    /**
     * What makes two loads "the same load" (section 10 compares them in grams).
     *
     * <p>The basis is part of the key, because 12 kg per dumbbell and a 12 kg barbell are the same
     * number and not the same load - one is twice the work. Keyed on grams alone they would merge,
     * and the screen would report the repetitions of one under the weight of the other.
     */
    private record LoadKey(long grams, boolean perImplement) {
    }

    public ExercisePersonalRecords {
        repsAtLoad = repsAtLoad == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(repsAtLoad));
        history = history == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(history));
    }

    public boolean isEmpty() {
        return maxLoad == null && maxSetVolume == null && maxSessionVolume == null
                && repsAtLoad.isEmpty();
    }

    /**
     * Reads the records out of an exercise's whole history.
     *
     * @param appearances every time the exercise was performed, OLDEST FIRST. The order decides
     *                    which values are a baseline, so a caller that hands them over newest
     *                    first would turn the first session's numbers into achievements
     */
    public static ExercisePersonalRecords of(List<ExerciseAppearance> appearances) {
        if (appearances == null || appearances.isEmpty()) {
            return NONE;
        }
        Record maxLoad = null;
        Record maxSetVolume = null;
        Record maxSessionVolume = null;
        Map<LoadKey, RepsAtLoad> bestRepsByLoad = new LinkedHashMap<>();
        List<Change> history = new ArrayList<>();

        for (List<ExerciseAppearance> session : SessionAppearances.group(appearances)) {
            ExerciseAppearance first = session.get(0);
            long sessionVolume = 0L;
            Record sessionLoad = null;
            Record sessionSetVolume = null;
            Map<LoadKey, RepsAtLoad> sessionReps = new LinkedHashMap<>();
            for (ExerciseAppearance appearance : session) {
                SessionExercise exercise = appearance.exercise();
                boolean perImplement = exercise.isLoadPerImplement();
                for (LoggedSet set : exercise.sets()) {
                    if (!set.isCompleted() || set.isWarmUp()) {
                        continue;
                    }
                    for (LoggedSet stage : set.completedWorkingStages()) {
                        Integer reps = exercise.totalRepsOf(stage);
                        Weight typed = stage.values().weight();
                        if (typed != null && reps != null && reps >= 1 && exercise.trackingType().usesWeight()) {
                            // Each stage has its own load and reps; the parent still counts as one set.
                            sessionLoad = better(sessionLoad, typed.grams(), appearance, false, perImplement);
                            sessionReps.merge(new LoadKey(typed.grams(), perImplement),
                                    new RepsAtLoad(typed.grams(), reps, appearance.sessionId(),
                                            appearance.localDate(), false, perImplement),
                                    (old, fresh) -> fresh.reps() > old.reps() ? fresh : old);
                        }
                    }
                    long setVolume = SessionVolume.ofSet(exercise, set).loadGrams();
                    if (setVolume > 0L) {
                        sessionSetVolume = better(sessionSetVolume, setVolume, appearance, false, false);
                        sessionVolume += setVolume;
                    }
                }
            }
            if (sessionLoad != null && (maxLoad == null || sessionLoad.value() > maxLoad.value())) {
                history.add(change(Kind.MAX_LOAD, sessionLoad, null, maxLoad == null));
                maxLoad = withBaseline(sessionLoad, maxLoad == null);
            }
            if (sessionSetVolume != null && (maxSetVolume == null
                    || sessionSetVolume.value() > maxSetVolume.value())) {
                history.add(change(Kind.MAX_SET_VOLUME, sessionSetVolume, null, maxSetVolume == null));
                maxSetVolume = withBaseline(sessionSetVolume, maxSetVolume == null);
            }
            if (sessionVolume > 0L && (maxSessionVolume == null
                    || sessionVolume > maxSessionVolume.value())) {
                history.add(new Change(Kind.MAX_SESSION_VOLUME, sessionVolume, null, false,
                        first.sessionId(), first.localDate(), maxSessionVolume == null));
                maxSessionVolume = better(maxSessionVolume, sessionVolume, first, maxSessionVolume == null,
                        false);
            }
            for (Map.Entry<LoadKey, RepsAtLoad> entry : sessionReps.entrySet()) {
                RepsAtLoad candidate = entry.getValue();
                RepsAtLoad old = bestRepsByLoad.get(entry.getKey());
                if (old == null || candidate.reps() > old.reps()) {
                    history.add(new Change(Kind.REPS_AT_LOAD, candidate.reps(), candidate.loadGrams(),
                            candidate.loadPerImplement(), candidate.sessionId(), candidate.localDate(),
                            old == null));
                    bestRepsByLoad.put(entry.getKey(), new RepsAtLoad(candidate.loadGrams(),
                            candidate.reps(), candidate.sessionId(), candidate.localDate(),
                            old == null, candidate.loadPerImplement()));
                }
            }
        }
        List<RepsAtLoad> reps = new ArrayList<>(bestRepsByLoad.values());
        // Heaviest first, and where the same number appears on two bases the per-implement one
        // comes first: it is the heavier work. A fixed order, so the list never shuffles between
        // reads of the same history.
        reps.sort(Comparator.comparingLong(RepsAtLoad::loadGrams)
                .thenComparing(RepsAtLoad::loadPerImplement)
                .reversed());
        return new ExercisePersonalRecords(maxLoad, maxSetVolume, maxSessionVolume, reps, history);
    }

    private static Change change(Kind kind, Record record, Long load, boolean baseline) {
        return new Change(kind, record.value(), load, record.loadPerImplement(),
                record.sessionId(), record.localDate(), baseline);
    }

    private static Record withBaseline(Record record, boolean baseline) {
        return new Record(record.value(), record.sessionId(), record.localDate(), baseline,
                record.loadPerImplement());
    }

    private static Record better(Record current, long candidate, ExerciseAppearance appearance,
                                 boolean baseline, boolean perImplement) {
        if (current != null && candidate <= current.value()) {
            return current;
        }
        return new Record(candidate, appearance.sessionId(), appearance.localDate(), baseline,
                perImplement);
    }
}
