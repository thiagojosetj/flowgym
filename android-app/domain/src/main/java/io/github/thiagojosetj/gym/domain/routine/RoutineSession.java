package io.github.thiagojosetj.gym.domain.routine;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Projection of a finished workout session consumed by the routine and adherence engine.
 */
public record RoutineSession(
        String sessionId,
        LocalDate localDate,
        String templateId,
        String routineId,
        LocalDate routineDate) {

    public RoutineSession {
        sessionId = RoutineRules.requireNonEmpty(sessionId, "sessionId");
        Objects.requireNonNull(localDate, "localDate is required");
        templateId = RoutineRules.normalizeOptional(templateId);
        routineId = RoutineRules.normalizeOptional(routineId);
        if (routineDate != null && routineId == null) {
            throw new IllegalArgumentException("routineId is required when routineDate is set");
        }
    }

    public static RoutineSession standalone(String sessionId, LocalDate localDate,
                                            String templateId) {
        return new RoutineSession(sessionId, localDate, templateId, null, null);
    }

    public static RoutineSession forRoutine(String sessionId, LocalDate localDate,
                                            String templateId, String routineId,
                                            LocalDate routineDate) {
        String requiredRoutineId = RoutineRules.requireNonEmpty(routineId, "routineId");
        Objects.requireNonNull(routineDate, "routineDate is required");
        return new RoutineSession(sessionId, localDate, templateId, requiredRoutineId, routineDate);
    }
}
