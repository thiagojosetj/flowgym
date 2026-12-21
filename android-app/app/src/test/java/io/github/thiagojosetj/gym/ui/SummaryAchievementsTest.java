package io.github.thiagojosetj.gym.ui;

import static org.junit.Assert.assertEquals;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import io.github.thiagojosetj.gym.data.repository.AchievementRepository;
import io.github.thiagojosetj.gym.ui.achievement.SummaryAchievements;

public class SummaryAchievementsTest {
    @Test public void groupsOnlyLevelsUnlockedByThisSession() {
        AchievementRepository.Card card = new AchievementRepository.Card("a", "Conquista", "", "",
                "SESSION_COUNT", 3L, Arrays.asList(
                new AchievementRepository.Level("Bronze", 1, 10L, "current", null),
                new AchievementRepository.Level("Prata", 2, 10L, "current", null),
                new AchievementRepository.Level("Ouro", 3, 9L, "other", null),
                new AchievementRepository.Level("Platina", 4, null, null, null)));
        assertEquals(Arrays.asList("Bronze", "Prata"), SummaryAchievements.levelsFor(card, "current"));
        assertEquals(List.of("Ouro"), SummaryAchievements.levelsFor(card, "other"));
    }
}
