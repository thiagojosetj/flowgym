package io.github.thiagojosetj.gym.domain.routine;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Append-only schedule adjustment event (PRODUCT_SPEC §12.2, DATABASE.md §3).
 */
public record RoutineAdjustment(
        String id,
        Kind kind,
        LocalDate effectiveDate,
        int days,
        String templateId,
        String sessionId,
        long createdAtMillis) {

    public enum Kind {
        /** Positive delays upcoming cycle slots (+k days); negative advances (-k days). */
        SHIFT,
        /** Marks {@code effectiveDate} as skipped without moving the rest of the schedule. */
        SKIP,
        /** Replaces {@code effectiveDate} with {@code templateId} without moving the schedule. */
        SUBSTITUTE
    }

    public RoutineAdjustment {
        id = RoutineRules.requireNonEmpty(id, "id");
        Objects.requireNonNull(kind, "kind is required");
        Objects.requireNonNull(effectiveDate, "effectiveDate is required");
        templateId = RoutineRules.normalizeOptional(templateId);
        sessionId = RoutineRules.normalizeOptional(sessionId);

        switch (kind) {
            case SHIFT -> {
                if (days == 0 || Math.abs(days) > RoutineRules.MAX_SHIFT_DAYS) {
                    throw new IllegalArgumentException(
                            "SHIFT days must be non-zero within [-" + RoutineRules.MAX_SHIFT_DAYS
                                    + ", " + RoutineRules.MAX_SHIFT_DAYS + "]");
                }
                if (templateId != null || sessionId != null) {
                    throw new IllegalArgumentException(
                            "SHIFT must not carry templateId or sessionId");
                }
            }
            case SKIP -> {
                if (days != 0 || templateId != null || sessionId != null) {
                    throw new IllegalArgumentException(
                            "SKIP must have days == 0 and no templateId or sessionId");
                }
            }
            case SUBSTITUTE -> {
                if (days != 0) {
                    throw new IllegalArgumentException("SUBSTITUTE must have days == 0");
                }
                templateId = RoutineRules.requireNonEmpty(templateId, "templateId");
            }
        }
    }

    public static RoutineAdjustment shift(String id, LocalDate effectiveDate, int days,
                                          long createdAtMillis) {
        return new RoutineAdjustment(id, Kind.SHIFT, effectiveDate, days, null, null,
                createdAtMillis);
    }

    public static RoutineAdjustment skip(String id, LocalDate effectiveDate, long createdAtMillis) {
        return new RoutineAdjustment(id, Kind.SKIP, effectiveDate, 0, null, null,
                createdAtMillis);
    }

    public static RoutineAdjustment substitute(String id, LocalDate effectiveDate,
                                               String templateId, String sessionId,
                                               long createdAtMillis) {
        return new RoutineAdjustment(id, Kind.SUBSTITUTE, effectiveDate, 0, templateId,
                sessionId, createdAtMillis);
    }
}
