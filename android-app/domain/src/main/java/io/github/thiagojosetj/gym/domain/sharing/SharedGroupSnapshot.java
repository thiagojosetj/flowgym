package io.github.thiagojosetj.gym.domain.sharing;

/**
 * Exercise group (superset, bi-set, tri-set, giant set) inside a shared template snapshot.
 */
public record SharedGroupSnapshot(
        String label,
        String techniqueCode,
        int restAfterRoundSeconds,
        int position) {

    public SharedGroupSnapshot {
        if (label == null || label.trim().isEmpty()) {
            throw new IllegalArgumentException("group label is required");
        }
        label = label.trim();
        if (techniqueCode != null) {
            String trimmed = techniqueCode.trim();
            techniqueCode = trimmed.isEmpty() ? null : trimmed;
        }
        if (restAfterRoundSeconds < 0) {
            restAfterRoundSeconds = 0;
        }
        if (position < 0) {
            throw new IllegalArgumentException("group position must be >= 0");
        }
    }
}
