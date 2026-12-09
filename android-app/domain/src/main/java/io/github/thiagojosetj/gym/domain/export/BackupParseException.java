package io.github.thiagojosetj.gym.domain.export;

/**
 * Typed failure thrown when inspecting or parsing a local JSON backup file (ADR-0051).
 * Compatible with Android API 28+ without core library desugaring.
 */
public final class BackupParseException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    public enum Reason {
        FILE_TOO_LARGE,
        INVALID_JSON,
        UNSUPPORTED_SCHEMA,
        MISSING_REQUIRED_FIELD,
        INVALID_VALUE
    }

    private final Reason reason;

    public BackupParseException(Reason reason, String message) {
        super(message);
        if (reason == null) {
            throw new IllegalArgumentException("reason must not be null");
        }
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
