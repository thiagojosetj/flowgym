package io.github.thiagojosetj.gym.data.repository;

import androidx.annotation.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import io.github.thiagojosetj.gym.data.local.entity.AchievementDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.AchievementTierEntity;
import io.github.thiagojosetj.gym.domain.achievement.AchievementCategory;
import io.github.thiagojosetj.gym.domain.achievement.AchievementDefinition;
import io.github.thiagojosetj.gym.domain.achievement.AchievementRuleType;
import io.github.thiagojosetj.gym.domain.achievement.AchievementTier;

/**
 * Deterministic bundled catalog of progressive achievements (PRODUCT_SPEC §13).
 *
 * <p>UUIDs are derived deterministically from stable codes so seeding with
 * {@code OnConflictStrategy.IGNORE} is idempotent across restarts and migrations.
 */
public final class BundledAchievements {

    // Stable catalog UUIDs verified in assets/catalog/catalog.json.
    public static final String BENCH_PRESS_BARBELL_ID = "6f81066c-093d-4a60-b555-30c716f99431";
    public static final String SQUAT_BARBELL_ID = "43692941-710e-4169-bc12-cf138f34fd10";
    public static final String BENT_OVER_ROW_BARBELL_ID = "afea2c23-f86d-42b4-911e-d68b4e937e2b";

    private static final List<AchievementDefinition> DEFINITIONS = buildDefinitions();

    private BundledAchievements() {
    }

    public static List<AchievementDefinition> definitions() {
        return DEFINITIONS;
    }

    static List<AchievementDefinitionEntity> definitionEntities() {
        List<AchievementDefinitionEntity> entities = new ArrayList<>(DEFINITIONS.size());
        for (AchievementDefinition def : DEFINITIONS) {
            AchievementDefinitionEntity entity = new AchievementDefinitionEntity();
            entity.id = def.id();
            entity.ownerUserId = null;
            entity.code = def.code();
            entity.category = def.category();
            entity.name = def.name();
            entity.description = def.description();
            entity.iconKey = def.iconKey();
            entity.ruleType = def.ruleType();
            entity.exerciseId = def.exerciseId();
            entity.sortOrder = def.sortOrder();
            entity.isActive = true;
            entities.add(entity);
        }
        return entities;
    }

    static List<AchievementTierEntity> tierEntities() {
        List<AchievementTierEntity> entities = new ArrayList<>(DEFINITIONS.size() * 4);
        for (AchievementDefinition def : DEFINITIONS) {
            for (AchievementTier tier : def.tiers()) {
                AchievementTierEntity entity = new AchievementTierEntity();
                entity.id = tier.id();
                entity.definitionId = def.id();
                entity.level = tier.level();
                entity.name = tier.name();
                entity.threshold = tier.threshold();
                entities.add(entity);
            }
        }
        return entities;
    }

    private static List<AchievementDefinition> buildDefinitions() {
        List<AchievementDefinition> list = new ArrayList<>();
        list.add(standard(
                "EXP_SESSIONS",
                AchievementCategory.EXPERIENCE,
                "Habitual na academia",
                "Conclua treinos registrados no histórico.",
                "experience_sessions",
                AchievementRuleType.TOTAL_SESSIONS,
                null,
                1,
                1L, 10L, 50L, 150L));
        list.add(standard(
                "EXP_SETS",
                AchievementCategory.EXPERIENCE,
                "Construtor de séries",
                "Complete séries válidas de trabalho.",
                "experience_sets",
                AchievementRuleType.TOTAL_SETS_COMPLETED,
                null,
                2,
                50L, 500L, 2_000L, 5_000L));
        list.add(standard(
                "VOL_TOTAL",
                AchievementCategory.VOLUME,
                "Toneladas acumuladas",
                "Some volume total de carga em treinos finalizados.",
                "volume_total",
                AchievementRuleType.TOTAL_VOLUME_KG,
                null,
                3,
                10_000L, 100_000L, 500_000L, 1_000_000L));
        list.add(standard(
                "CON_STREAK",
                AchievementCategory.CONSISTENCY,
                "Ritmo contínuo",
                "Treine em dias consecutivos sem quebrar a sequência.",
                "consistency_streak",
                AchievementRuleType.CONSISTENCY_STREAK_DAYS,
                null,
                4,
                3L, 7L, 14L, 30L));
        list.add(standard(
                "ADH_STREAK",
                AchievementCategory.ADHERENCE,
                "Fiel ao plano",
                "Mantenha dias seguidos de aderência à sua rotina ativa.",
                "adherence_streak",
                AchievementRuleType.ADHERENCE_STREAK_DAYS,
                null,
                5,
                7L, 14L, 30L, 60L));
        list.add(standard(
                "REC_PRS",
                AchievementCategory.RECORDS,
                "Quebra-recordes",
                "Supere marcas anteriores além da linha de base.",
                "records_pr",
                AchievementRuleType.TOTAL_PERSONAL_RECORDS,
                null,
                6,
                1L, 10L, 25L, 100L));
        list.add(standard(
                "STR_BENCH_BAR",
                AchievementCategory.STRENGTH,
                "Supino de ferro",
                "Atinja a carga registrada no Supino reto com barra.",
                "strength_bench",
                AchievementRuleType.EXERCISE_MAX_WEIGHT_GRAMS,
                BENCH_PRESS_BARBELL_ID,
                7,
                60_000L, 80_000L, 100_000L, 120_000L));
        list.add(standard(
                "STR_SQUAT_BAR",
                AchievementCategory.STRENGTH,
                "Base sólida",
                "Atinja a carga registrada no Agachamento livre com barra.",
                "strength_squat",
                AchievementRuleType.EXERCISE_MAX_WEIGHT_GRAMS,
                SQUAT_BARBELL_ID,
                8,
                80_000L, 100_000L, 140_000L, 180_000L));
        list.add(standard(
                "STR_ROW_BAR",
                AchievementCategory.STRENGTH,
                "Costas de aço",
                "Atinja a carga registrada na Remada curvada com barra.",
                "strength_row",
                AchievementRuleType.EXERCISE_MAX_WEIGHT_GRAMS,
                BENT_OVER_ROW_BARBELL_ID,
                9,
                60_000L, 80_000L, 100_000L, 120_000L));
        return Collections.unmodifiableList(list);
    }

    private static AchievementDefinition standard(
            String code,
            AchievementCategory category,
            String name,
            String description,
            String iconKey,
            AchievementRuleType ruleType,
            @Nullable String exerciseId,
            int sortOrder,
            long bronze,
            long silver,
            long gold,
            long platinum) {
        List<AchievementTier> tiers = new ArrayList<>(4);
        tiers.add(new AchievementTier(tierUuid(code, 1), 1, "Bronze", bronze));
        tiers.add(new AchievementTier(tierUuid(code, 2), 2, "Prata", silver));
        tiers.add(new AchievementTier(tierUuid(code, 3), 3, "Ouro", gold));
        tiers.add(new AchievementTier(tierUuid(code, 4), 4, "Platina", platinum));
        return new AchievementDefinition(
                defUuid(code),
                code,
                category,
                name,
                description,
                iconKey,
                ruleType,
                exerciseId,
                sortOrder,
                tiers);
    }

    private static String defUuid(String code) {
        return stableUuid("flowgym:achievement:def:" + code);
    }

    private static String tierUuid(String code, int level) {
        return stableUuid("flowgym:achievement:tier:" + code + ":" + level);
    }

    private static String stableUuid(String key) {
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)).toString();
    }
}
