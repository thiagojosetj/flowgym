package io.github.thiagojosetj.gym.domain.progress;

import java.util.List;

import io.github.thiagojosetj.gym.domain.model.SideMode;
import io.github.thiagojosetj.gym.domain.model.TrackingType;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.domain.session.LoggedSet;
import io.github.thiagojosetj.gym.domain.session.SessionExercise;

/**
 * Estimated one-repetition maximum using the Epley formula (PRODUCT_SPEC §10 / §18 Q6).
 *
 * <p>Deliberately bounded to {@code 1 <= reps <= 10} and positive external loads: Epley diverges
 * sharply above 10 reps, so sets with 11+ reps or without external load produce {@code null} rather
 * than an invented number.
 */
public final class EstimatedOneRm {

    public static final int MAX_REPS = 10;

    /**
     * Best estimated 1RM found across the exercise's history, tagged with its source set so the
     * screen can label it explicitly as an estimate.
     */
    public record Best(
            long estimatedGrams,
            long sourceWeightGrams,
            int sourceReps,
            String sessionId,
            String localDate,
            boolean loadPerImplement) {
    }

    private EstimatedOneRm() {
    }

    /**
     * Estimates 1RM in grams via Epley ({@code weight * (1 + reps / 30)}), or returns {@code null}
     * when {@code reps > 10}, {@code reps < 1}, or {@code weightGrams <= 0}. Exact load is returned
     * for a 1-rep maximum.
     */
    public static Long estimateGrams(long weightGrams, int reps) {
        if (weightGrams <= 0L || reps < 1 || reps > MAX_REPS) {
            return null;
        }
        if (reps == 1) {
            return weightGrams;
        }
        return Math.round(weightGrams * (1.0d + (reps / 30.0d)));
    }

    /**
     * Scans chronological exercise appearances (oldest first) and returns the highest valid Epley
     * 1RM, keeping the earliest occurrence on ties. Returns {@code null} when no qualifying set
     * exists.
     */
    public static Best bestOf(List<ExerciseAppearance> appearances) {
        if (appearances == null || appearances.isEmpty()) {
            return null;
        }
        Best best = null;
        for (ExerciseAppearance appearance : appearances) {
            SessionExercise exercise = appearance.exercise();
            TrackingType tracking = exercise.trackingType();
            if (tracking == TrackingType.BODYWEIGHT_REPS
                    || !tracking.usesWeight()
                    || !tracking.usesReps()) {
                continue;
            }
            for (LoggedSet set : exercise.sets()) {
                if (!set.isCompleted() || set.isWarmUp()) {
                    continue;
                }
                best = consider(best, appearance, exercise, set);
                for (LoggedSet segment : set.segments()) {
                    if (segment.isCompleted()) {
                        best = consider(best, appearance, exercise, segment);
                    }
                }
            }
        }
        return best;
    }

    private static Best consider(Best best, ExerciseAppearance appearance,
                                 SessionExercise exercise, LoggedSet set) {
        Weight weight = set.values().weight();
        Integer reps = singleEffortReps(exercise, set);
        if (weight == null || reps == null) {
            return best;
        }
        Long estimated = estimateGrams(weight.grams(), reps);
        if (estimated == null) {
            return best;
        }
        if (best == null || estimated > best.estimatedGrams()) {
            return new Best(
                    estimated,
                    weight.grams(),
                    reps,
                    appearance.sessionId(),
                    appearance.localDate(),
                    exercise.isLoadPerImplement());
        }
        return best;
    }

    private static Integer singleEffortReps(SessionExercise exercise, LoggedSet set) {
        if (exercise.isUnilateral() && exercise.sideMode() == SideMode.PER_SIDE) {
            Integer left = set.values().repsLeft();
            Integer right = set.values().repsRight();
            if (left != null && right != null) {
                return Math.min(left, right);
            }
        }
        return set.values().reps();
    }
}
