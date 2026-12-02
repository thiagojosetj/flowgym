package io.github.thiagojosetj.gym.domain.sharing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import io.github.thiagojosetj.gym.domain.library.CustomExerciseDraft;
import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.TrackingType;

/**
 * Whitelisted exercise metadata inside a shared workout or routine snapshot (PRODUCT_SPEC §14).
 *
 * <p>Compatible with Android API 28+ without core library desugaring.
 */
public record SharedExerciseSpec(
        String catalogCode,
        String name,
        TrackingType trackingType,
        LoadBasis loadBasis,
        int implementCount,
        Laterality laterality,
        List<String> primaryMuscleCodes,
        List<String> secondaryMuscleCodes,
        List<String> equipmentCodes,
        String description,
        String instructions,
        String tips,
        String commonMistakes) {

    public SharedExerciseSpec {
        catalogCode = normalizeOptional(catalogCode);
        name = requireName(name);
        Objects.requireNonNull(trackingType, "trackingType is required");
        Objects.requireNonNull(loadBasis, "loadBasis is required");
        Objects.requireNonNull(laterality, "laterality is required");
        boolean supportsLoad = trackingType == TrackingType.WEIGHT_REPS
                || trackingType == TrackingType.WEIGHT_DURATION;
        if (!supportsLoad) {
            loadBasis = LoadBasis.TOTAL;
            implementCount = 1;
        } else if (loadBasis == LoadBasis.TOTAL) {
            implementCount = 1;
        } else if (implementCount < 1 || implementCount > 2) {
            implementCount = laterality == Laterality.UNILATERAL ? 1 : 2;
        }
        primaryMuscleCodes = immutableCopy(primaryMuscleCodes);
        secondaryMuscleCodes = immutableCopy(secondaryMuscleCodes);
        equipmentCodes = immutableCopy(equipmentCodes);
        description = normalizeOptional(description);
        instructions = normalizeOptional(instructions);
        tips = normalizeOptional(tips);
        commonMistakes = normalizeOptional(commonMistakes);
    }

    /** Stable deduplication key for custom exercises inside the same shared payload. */
    public String logicalKey() {
        if (catalogCode != null) {
            return "catalog:" + catalogCode;
        }
        return "custom:" + name + "|" + trackingType.name() + "|" + loadBasis.name()
                + "|" + implementCount + "|" + laterality.name();
    }

    /** Creates an unlinked custom exercise draft when the catalog does not provide {@code catalogCode}. */
    public CustomExerciseDraft toNewCustomExercise(String newId,
                                                   List<String> primaryMuscleIds,
                                                   List<String> secondaryMuscleIds,
                                                   List<String> equipmentIds) {
        return CustomExerciseDraft.existing(
                newId,
                name,
                null,
                description,
                instructions,
                tips,
                commonMistakes,
                null,
                trackingType,
                loadBasis,
                implementCount,
                laterality,
                primaryMuscleIds,
                secondaryMuscleIds,
                equipmentIds);
    }

    private static String requireName(String value) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("exercise name is required");
        }
        return value.trim();
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static List<String> immutableCopy(List<String> source) {
        if (source == null || source.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> out = new ArrayList<>(source.size());
        for (String item : source) {
            if (item != null && !item.trim().isEmpty()) {
                out.add(item.trim());
            }
        }
        return Collections.unmodifiableList(out);
    }
}
