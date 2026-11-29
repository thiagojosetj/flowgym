package io.github.thiagojosetj.gym.domain.library;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.TrackingType;
import io.github.thiagojosetj.gym.domain.util.IdGenerator;
import io.github.thiagojosetj.gym.domain.util.TextNormalizer;

/**
 * Editable custom exercise aggregate (PRODUCT_SPEC LIB-06).
 *
 * <p>All invariants live here so they run on the JVM without Android: a custom exercise always has
 * a non-blank name, at least one primary muscle (index 0 is the highlighted one), disjoint primary
 * and secondary muscles, normalized search text including aliases, and load basis / implement count
 * consistent with its {@link TrackingType}.
 */
public final class CustomExerciseDraft {

    /** Validation problems. The UI maps each code to a localized message. */
    public enum Error {
        NAME_BLANK,
        NAME_TOO_LONG,
        ALIASES_TOO_LONG,
        DESCRIPTION_TOO_LONG,
        INSTRUCTIONS_TOO_LONG,
        TIPS_TOO_LONG,
        COMMON_MISTAKES_TOO_LONG,
        NOTES_TOO_LONG,
        NO_PRIMARY_MUSCLE,
        TOO_MANY_PRIMARY_MUSCLES,
        TOO_MANY_SECONDARY_MUSCLES,
        TOO_MANY_EQUIPMENT,
        INVALID_IMPLEMENT_COUNT
    }

    private final String id;
    private boolean isNew;
    private String name;
    private String aliases;
    private String description;
    private String instructions;
    private String tips;
    private String commonMistakes;
    private String notes;
    private TrackingType trackingType;
    private LoadBasis loadBasis;
    private int implementCount;
    private Laterality laterality;
    private final List<String> primaryMuscleIds;
    private final List<String> secondaryMuscleIds;
    private final List<String> equipmentIds;
    private boolean modified;

    private CustomExerciseDraft(String id, boolean isNew, String name, String aliases,
                                String description, String instructions, String tips,
                                String commonMistakes, String notes, TrackingType trackingType,
                                LoadBasis loadBasis, int implementCount, Laterality laterality,
                                List<String> primaryMuscleIds, List<String> secondaryMuscleIds,
                                List<String> equipmentIds) {
        this.id = Objects.requireNonNull(id, "id");
        this.isNew = isNew;
        this.name = name == null ? "" : name.trim();
        this.aliases = blankToNull(aliases);
        this.description = blankToNull(description);
        this.instructions = blankToNull(instructions);
        this.tips = blankToNull(tips);
        this.commonMistakes = blankToNull(commonMistakes);
        this.notes = blankToNull(notes);
        this.trackingType = Objects.requireNonNull(trackingType, "trackingType");
        this.loadBasis = Objects.requireNonNull(loadBasis, "loadBasis");
        this.implementCount = implementCount;
        this.laterality = Objects.requireNonNull(laterality, "laterality");
        this.primaryMuscleIds = deduplicate(primaryMuscleIds);
        this.secondaryMuscleIds = subtract(deduplicate(secondaryMuscleIds), this.primaryMuscleIds);
        this.equipmentIds = deduplicate(equipmentIds);
        normalizeLoadSemantics();
    }

    /** A brand-new custom exercise with sensible defaults. */
    public static CustomExerciseDraft newExercise(IdGenerator ids) {
        return new CustomExerciseDraft(ids.newId(), true, "", null, null, null, null, null, null,
                TrackingType.WEIGHT_REPS, LoadBasis.TOTAL, 1, Laterality.BILATERAL,
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList());
    }

    /** Rebuilds an existing custom exercise loaded from storage. */
    public static CustomExerciseDraft existing(String id, String name, String aliases,
                                               String description, String instructions, String tips,
                                               String commonMistakes, String notes,
                                               TrackingType trackingType, LoadBasis loadBasis,
                                               int implementCount, Laterality laterality,
                                               List<String> primaryMuscleIds,
                                               List<String> secondaryMuscleIds,
                                               List<String> equipmentIds) {
        return new CustomExerciseDraft(id, false, name, aliases, description, instructions, tips,
                commonMistakes, notes, trackingType, loadBasis, implementCount, laterality,
                primaryMuscleIds, secondaryMuscleIds, equipmentIds);
    }

    // ------------------------------------------------------------------ reading

    public String id() {
        return id;
    }

    /** True until the first save; decides between insert and update in the repository. */
    public boolean isNew() {
        return isNew;
    }

    public String name() {
        return name;
    }

    public String aliases() {
        return aliases;
    }

    public String description() {
        return description;
    }

    public String instructions() {
        return instructions;
    }

    public String tips() {
        return tips;
    }

    public String commonMistakes() {
        return commonMistakes;
    }

    public String notes() {
        return notes;
    }

    public TrackingType trackingType() {
        return trackingType;
    }

    /** Load basis is only meaningful when {@link #supportsLoadBasis()} is true; otherwise TOTAL. */
    public LoadBasis effectiveLoadBasis() {
        return supportsLoadBasis() ? loadBasis : LoadBasis.TOTAL;
    }

    /** Number of simultaneous implements; always 1 unless load is PER_IMPLEMENT. */
    public int effectiveImplementCount() {
        return effectiveLoadBasis() == LoadBasis.PER_IMPLEMENT ? implementCount : 1;
    }

    public Laterality laterality() {
        return laterality;
    }

    public List<String> primaryMuscleIds() {
        return Collections.unmodifiableList(primaryMuscleIds);
    }

    public List<String> secondaryMuscleIds() {
        return Collections.unmodifiableList(secondaryMuscleIds);
    }

    public List<String> equipmentIds() {
        return Collections.unmodifiableList(equipmentIds);
    }

    /** Only weighted types can choose between total load and per-implement load (PRODUCT_SPEC §6.4). */
    public boolean supportsLoadBasis() {
        return trackingType == TrackingType.WEIGHT_REPS || trackingType == TrackingType.WEIGHT_DURATION;
    }

    /** Normalized name + aliases for accent- and case-insensitive library search (ADR-0014). */
    public String searchText() {
        return TextNormalizer.normalize(aliases == null ? name : name + " " + aliases);
    }

    public boolean isModified() {
        return modified;
    }

    public void markSaved() {
        isNew = false;
        modified = false;
    }

    // ------------------------------------------------------------------ editing

    public void rename(String value) {
        String trimmed = value == null ? "" : value.trim();
        if (!trimmed.equals(name)) {
            name = trimmed;
            modified = true;
        }
    }

    public void setAliases(String text) {
        String value = blankToNull(text);
        if (!Objects.equals(value, aliases)) {
            aliases = value;
            modified = true;
        }
    }

    public void setDescription(String text) {
        String value = blankToNull(text);
        if (!Objects.equals(value, description)) {
            description = value;
            modified = true;
        }
    }

    public void setInstructions(String text) {
        String value = blankToNull(text);
        if (!Objects.equals(value, instructions)) {
            instructions = value;
            modified = true;
        }
    }

    public void setTips(String text) {
        String value = blankToNull(text);
        if (!Objects.equals(value, tips)) {
            tips = value;
            modified = true;
        }
    }

    public void setCommonMistakes(String text) {
        String value = blankToNull(text);
        if (!Objects.equals(value, commonMistakes)) {
            commonMistakes = value;
            modified = true;
        }
    }

    public void setNotes(String text) {
        String value = blankToNull(text);
        if (!Objects.equals(value, notes)) {
            notes = value;
            modified = true;
        }
    }

    public void setTrackingType(TrackingType type) {
        TrackingType next = Objects.requireNonNull(type, "trackingType");
        if (next != trackingType) {
            trackingType = next;
            normalizeLoadSemantics();
            modified = true;
        }
    }

    public void setLoadBasis(LoadBasis basis) {
        LoadBasis next = Objects.requireNonNull(basis, "loadBasis");
        if (!supportsLoadBasis()) {
            return;
        }
        if (next != loadBasis) {
            loadBasis = next;
            if (loadBasis == LoadBasis.PER_IMPLEMENT) {
                implementCount = laterality == Laterality.UNILATERAL ? 1 : 2;
            } else {
                implementCount = 1;
            }
            modified = true;
        }
    }

    public void setImplementCount(int count) {
        if (effectiveLoadBasis() != LoadBasis.PER_IMPLEMENT) {
            return;
        }
        if (count != implementCount) {
            implementCount = count;
            modified = true;
        }
    }

    public void setLaterality(Laterality nextLaterality) {
        Laterality next = Objects.requireNonNull(nextLaterality, "laterality");
        if (next != laterality) {
            laterality = next;
            modified = true;
        }
    }

    /**
     * Replaces the primary muscles (preserving order; index 0 is highlighted). Any muscle now
     * marked as primary is removed from secondary muscles so a muscle never appears in both roles.
     */
    public void setPrimaryMuscles(List<String> ids) {
        List<String> nextPrimary = deduplicate(ids);
        List<String> nextSecondary = subtract(secondaryMuscleIds, nextPrimary);
        if (!nextPrimary.equals(primaryMuscleIds) || !nextSecondary.equals(secondaryMuscleIds)) {
            primaryMuscleIds.clear();
            primaryMuscleIds.addAll(nextPrimary);
            secondaryMuscleIds.clear();
            secondaryMuscleIds.addAll(nextSecondary);
            modified = true;
        }
    }

    /**
     * Replaces the secondary muscles (preserving order). Any muscle already in primary muscles is
     * ignored so primary always wins over secondary.
     */
    public void setSecondaryMuscles(List<String> ids) {
        List<String> nextSecondary = subtract(deduplicate(ids), primaryMuscleIds);
        if (!nextSecondary.equals(secondaryMuscleIds)) {
            secondaryMuscleIds.clear();
            secondaryMuscleIds.addAll(nextSecondary);
            modified = true;
        }
    }

    /** Replaces the equipment list (preserving order; index 0 is primary equipment). */
    public void setEquipment(List<String> ids) {
        List<String> next = deduplicate(ids);
        if (!next.equals(equipmentIds)) {
            equipmentIds.clear();
            equipmentIds.addAll(next);
            modified = true;
        }
    }

    // ------------------------------------------------------------------ validation

    public List<Error> validate() {
        List<Error> errors = new ArrayList<>();
        if (name.isEmpty()) {
            errors.add(Error.NAME_BLANK);
        } else if (name.length() > ExerciseRules.MAX_NAME_LENGTH) {
            errors.add(Error.NAME_TOO_LONG);
        }
        if (aliases != null && aliases.length() > ExerciseRules.MAX_ALIASES_LENGTH) {
            errors.add(Error.ALIASES_TOO_LONG);
        }
        if (description != null && description.length() > ExerciseRules.MAX_DESCRIPTION_LENGTH) {
            errors.add(Error.DESCRIPTION_TOO_LONG);
        }
        if (instructions != null && instructions.length() > ExerciseRules.MAX_INSTRUCTIONS_LENGTH) {
            errors.add(Error.INSTRUCTIONS_TOO_LONG);
        }
        if (tips != null && tips.length() > ExerciseRules.MAX_TIPS_LENGTH) {
            errors.add(Error.TIPS_TOO_LONG);
        }
        if (commonMistakes != null && commonMistakes.length() > ExerciseRules.MAX_COMMON_MISTAKES_LENGTH) {
            errors.add(Error.COMMON_MISTAKES_TOO_LONG);
        }
        if (notes != null && notes.length() > ExerciseRules.MAX_NOTES_LENGTH) {
            errors.add(Error.NOTES_TOO_LONG);
        }
        if (primaryMuscleIds.isEmpty()) {
            errors.add(Error.NO_PRIMARY_MUSCLE);
        } else if (primaryMuscleIds.size() > ExerciseRules.MAX_PRIMARY_MUSCLES) {
            errors.add(Error.TOO_MANY_PRIMARY_MUSCLES);
        }
        if (secondaryMuscleIds.size() > ExerciseRules.MAX_SECONDARY_MUSCLES) {
            errors.add(Error.TOO_MANY_SECONDARY_MUSCLES);
        }
        if (equipmentIds.size() > ExerciseRules.MAX_EQUIPMENT) {
            errors.add(Error.TOO_MANY_EQUIPMENT);
        }
        if (effectiveLoadBasis() == LoadBasis.PER_IMPLEMENT
                && (implementCount < ExerciseRules.MIN_IMPLEMENT_COUNT
                || implementCount > ExerciseRules.MAX_IMPLEMENT_COUNT)) {
            errors.add(Error.INVALID_IMPLEMENT_COUNT);
        }
        return Collections.unmodifiableList(errors);
    }

    // ------------------------------------------------------------------ helpers

    private void normalizeLoadSemantics() {
        if (!supportsLoadBasis()) {
            loadBasis = LoadBasis.TOTAL;
            implementCount = 1;
        } else if (loadBasis == LoadBasis.TOTAL) {
            implementCount = 1;
        }
    }

    private static String blankToNull(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static List<String> deduplicate(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return new ArrayList<>();
        }
        Set<String> seen = new LinkedHashSet<>();
        for (String id : ids) {
            if (id != null && !id.trim().isEmpty()) {
                seen.add(id.trim());
            }
        }
        return new ArrayList<>(seen);
    }

    private static List<String> subtract(List<String> base, List<String> excluded) {
        if (base.isEmpty() || excluded.isEmpty()) {
            return new ArrayList<>(base);
        }
        Set<String> excludedSet = new LinkedHashSet<>(excluded);
        List<String> out = new ArrayList<>(base.size());
        for (String id : base) {
            if (!excludedSet.contains(id)) {
                out.add(id);
            }
        }
        return out;
    }
}
