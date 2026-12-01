package io.github.thiagojosetj.gym.domain.achievement;

/**
 * One progressive tier (1=Bronze, 2=Prata, 3=Ouro, 4=Platina) belonging to an
 * {@link AchievementDefinition}.
 */
public record AchievementTier(
        String id,
        int level,
        String name,
        long threshold) {

    public AchievementTier {
        if (id == null || id.trim().isEmpty()) {
            throw new IllegalArgumentException("tier id is required");
        }
        id = id.trim();
        if (level < 1 || level > 4) {
            throw new IllegalArgumentException("tier level must be 1..4, got " + level);
        }
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("tier name is required");
        }
        name = name.trim();
        if (threshold <= 0L) {
            throw new IllegalArgumentException("threshold must be > 0, got " + threshold);
        }
    }
}
