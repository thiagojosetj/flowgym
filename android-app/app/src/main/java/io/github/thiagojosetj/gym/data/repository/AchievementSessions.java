package io.github.thiagojosetj.gym.data.repository;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.entity.SessionExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutSessionEntity;
import io.github.thiagojosetj.gym.data.local.row.ActiveSetRow;
import io.github.thiagojosetj.gym.domain.achievement.AchievementEngine;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.TrackingType;
import io.github.thiagojosetj.gym.domain.progress.ExerciseAppearance;
import io.github.thiagojosetj.gym.domain.progress.ExercisePersonalRecords;
import io.github.thiagojosetj.gym.domain.session.LoggedSet;
import io.github.thiagojosetj.gym.domain.session.SessionExercise;
import io.github.thiagojosetj.gym.domain.session.SessionVolume;

/** Maps one transactional snapshot of the current user's completed history. */
final class AchievementSessions {
    private AchievementSessions() {}

    static List<AchievementEngine.Session> load(AppDatabase database) {
        return database.runInTransaction(() -> {
            List<WorkoutSessionEntity> sessions = database.sessionDao().achievementSessions();
            Map<String, String> sessionByExercise = new HashMap<>();
            for (SessionExerciseEntity exercise : database.sessionDao().achievementExercises()) {
                sessionByExercise.put(exercise.id, exercise.sessionId);
            }
            Map<String, List<ActiveSetRow>> rowsByExercise = new LinkedHashMap<>();
            for (ActiveSetRow row : database.sessionDao().achievementRows()) {
                rowsByExercise.computeIfAbsent(row.sessionExerciseId, id -> new ArrayList<>()).add(row);
            }
            Map<String, List<SessionExercise>> bySession = new HashMap<>();
            for (Map.Entry<String, List<ActiveSetRow>> entry : rowsByExercise.entrySet()) {
                String sessionId = sessionByExercise.get(entry.getKey());
                if (sessionId == null) continue;
                bySession.computeIfAbsent(sessionId, id -> new ArrayList<>()).addAll(
                        SessionMapper.toExercises(entry.getValue(), Collections.emptyList()));
            }
            Map<String, List<ExerciseAppearance>> appearances = new HashMap<>();
            for (WorkoutSessionEntity session : sessions) {
                for (SessionExercise exercise : bySession.getOrDefault(session.id, Collections.emptyList())) {
                    appearances.computeIfAbsent(exercise.exerciseId(), id -> new ArrayList<>())
                            .add(new ExerciseAppearance(session.id, session.localDate, session.startedAt, exercise));
                }
            }
            Map<String, Integer> recordsBySession = new HashMap<>();
            for (List<ExerciseAppearance> exercise : appearances.values()) {
                for (ExercisePersonalRecords.Change change : ExercisePersonalRecords.of(exercise).history()) {
                    if (!change.isBaseline()) recordsBySession.merge(change.sessionId(), 1, Integer::sum);
                }
            }
            List<AchievementEngine.Session> result = new ArrayList<>();
            for (WorkoutSessionEntity session : sessions) {
                long sets = 0;
                long volume = 0;
                boolean hasVolume = false;
                Map<String, Long> maxLoads = new HashMap<>();
                for (SessionExercise exercise : bySession.getOrDefault(session.id, Collections.emptyList())) {
                    SessionVolume.Totals totals = SessionVolume.ofExercise(exercise);
                    if (totals.countedSets() > 0) hasVolume = true;
                    long amount = totals.loadGrams();
                    if (amount > 0) {
                        volume = Long.MAX_VALUE - volume < amount ? Long.MAX_VALUE : volume + amount;
                    }
                    for (LoggedSet set : exercise.sets()) {
                        if (!set.isCompleted() || set.isWarmUp()) continue;
                        sets++;
                        if (exercise.loadBasis() != LoadBasis.TOTAL
                                || exercise.trackingType() != TrackingType.WEIGHT_REPS) continue;
                        for (LoggedSet stage : set.completedWorkingStages()) {
                            Integer reps = exercise.totalRepsOf(stage);
                            if (stage.values().weight() != null && reps != null && reps > 0
                                    && stage.values().weight().grams() > 0) {
                                maxLoads.merge(exercise.exerciseId(), stage.values().weight().grams(), Math::max);
                            }
                        }
                    }
                }
                if (sets == 0) continue;
                result.add(new AchievementEngine.Session(session.id, session.endedAt, session.localDate,
                        sets, hasVolume ? volume : -1L,
                        session.routineId != null && session.routineDate != null,
                        recordsBySession.getOrDefault(session.id, 0), maxLoads));
            }
            return Collections.unmodifiableList(result);
        });
    }
}
