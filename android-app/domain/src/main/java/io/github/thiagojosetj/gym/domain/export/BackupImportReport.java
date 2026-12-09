package io.github.thiagojosetj.gym.domain.export;

/**
 * Summary of what a non-destructive JSON backup restore added locally vs. skipped safely (ADR-0051).
 * Compatible with Android API 28+ without core library desugaring.
 */
public record BackupImportReport(
        int templatesImported,
        int sessionsImported,
        int bodyMeasurementsImported,
        int customExercisesImported,
        int routinesImported,
        int goalsImported,
        int personalRecordsImported,
        int achievementsImported,
        int settingsImported,
        int skippedExisting,
        int skippedUnresolved
) {
    public int totalImported() {
        return templatesImported
                + sessionsImported
                + bodyMeasurementsImported
                + customExercisesImported
                + routinesImported
                + goalsImported
                + personalRecordsImported
                + achievementsImported
                + settingsImported;
    }
}
