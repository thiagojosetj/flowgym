package io.github.thiagojosetj.gym.domain.achievement;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Output of {@link AchievementEvaluator#evaluate}: full progress list and newly unlocked tiers. */
public record AchievementEvaluation(
        List<AchievementProgress> progress,
        List<NewlyUnlocked> newlyUnlocked) {

    public record NewlyUnlocked(
            AchievementDefinition definition,
            AchievementTier tier) {
    }

    public AchievementEvaluation {
        progress = progress == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(progress));
        newlyUnlocked = newlyUnlocked == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(newlyUnlocked));
    }
}
