package io.github.thiagojosetj.gym.data.local.row;

/**
 * Single lightweight projection observed by {@link io.github.thiagojosetj.gym.data.repository.AchievementRepository}
 * so the Achievements screen reacts immediately to new unlocks or completed/deleted sessions.
 */
public class AchievementTriggerRow {

    public int unlockedCount;
    public long unlockedStamp;
    public long sessionStamp;
    public long routineStamp;
}
