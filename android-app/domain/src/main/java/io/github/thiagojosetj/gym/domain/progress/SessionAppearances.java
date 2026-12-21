package io.github.thiagojosetj.gym.domain.progress;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Groups exercise blocks by session, retaining the chronological input order. */
final class SessionAppearances {
    private SessionAppearances() {
    }

    static Collection<List<ExerciseAppearance>> group(List<ExerciseAppearance> appearances) {
        Map<String, List<ExerciseAppearance>> sessions = new LinkedHashMap<>();
        if (appearances != null) {
            for (ExerciseAppearance appearance : appearances) {
                sessions.computeIfAbsent(appearance.sessionId(), id -> new ArrayList<>()).add(appearance);
            }
        }
        return sessions.values();
    }
}
