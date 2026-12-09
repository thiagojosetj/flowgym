package io.github.thiagojosetj.gym.domain.export;

import java.time.LocalDate;

/**
 * Pure filename builders for offline-first user data exports (ADR-0050).
 */
public final class ExportFilename {

    private ExportFilename() {
    }

    public static String jsonBackup(LocalDate exportedOn) {
        if (exportedOn == null) {
            throw new IllegalArgumentException("exportedOn must not be null");
        }
        return "flowgym-backup-" + exportedOn + ".json";
    }

    public static String csvHistory(LocalDate exportedOn) {
        if (exportedOn == null) {
            throw new IllegalArgumentException("exportedOn must not be null");
        }
        return "flowgym-historico-" + exportedOn + ".csv";
    }

    public static String csvBodyMeasurements(LocalDate exportedOn) {
        if (exportedOn == null) {
            throw new IllegalArgumentException("exportedOn must not be null");
        }
        return "flowgym-medidas-" + exportedOn + ".csv";
    }
}
