package io.github.thiagojosetj.gym.data.local.dao;

import static io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity.CURRENT_USER_ID_SQL;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import java.util.List;

import io.github.thiagojosetj.gym.data.local.entity.ExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseEquipmentEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseMuscleEntity;
import io.github.thiagojosetj.gym.data.local.row.ExerciseListRow;
import io.github.thiagojosetj.gym.data.local.row.ExerciseMuscleRow;
import io.github.thiagojosetj.gym.data.local.row.ExerciseRefRow;
import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.MuscleRole;
import io.github.thiagojosetj.gym.domain.model.TrackingType;

@Dao
public interface ExerciseDao {

    /** Highlighted primary muscle of exercise {@code e}: the PRIMARY link with the lowest sort_order. */
    String PRIMARY_MUSCLE_NAME_SQL =
            "(SELECT m.name FROM exercise_muscle em JOIN muscle m ON m.id = em.muscle_id"
                    + " WHERE em.exercise_id = e.id AND em.role = 'PRIMARY'"
                    + " ORDER BY em.sort_order LIMIT 1)";

    String PRIMARY_GROUP_NAME_SQL =
            "(SELECT COALESCE(p.name, m.name) FROM exercise_muscle em"
                    + " JOIN muscle m ON m.id = em.muscle_id LEFT JOIN muscle p ON p.id = m.parent_id"
                    + " WHERE em.exercise_id = e.id AND em.role = 'PRIMARY'"
                    + " ORDER BY em.sort_order LIMIT 1)";

    String PRIMARY_EQUIPMENT_CODE_SQL =
            "(SELECT q.code FROM exercise_equipment ee JOIN equipment q ON q.id = ee.equipment_id"
                    + " WHERE ee.exercise_id = e.id ORDER BY ee.is_primary DESC, q.sort_order LIMIT 1)";

    String PRIMARY_EQUIPMENT_NAME_SQL =
            "(SELECT q.name FROM exercise_equipment ee JOIN equipment q ON q.id = ee.equipment_id"
                    + " WHERE ee.exercise_id = e.id ORDER BY ee.is_primary DESC, q.sort_order LIMIT 1)";

    /** System exercises plus the current user's own, never deleted ones. */
    String VISIBLE_SQL =
            "e.deleted_at IS NULL AND (e.owner_user_id IS NULL OR e.owner_user_id = " + CURRENT_USER_ID_SQL + ")";

    /**
     * The library, filtered. Every filter is optional and they combine with AND.
     *
     * @param likeQuery      normalized and LIKE-escaped query ('' = no text filter)
     * @param muscleId       group or subgroup id; a group also matches its subgroups
     * @param roleScope      PRIMARY, SECONDARY or ANY
     * @param equipmentIds   match exercises using any of these
     * @param equipmentCount size of equipmentIds (0 disables the equipment filter)
     */
    @Query("SELECT e.id, e.name, "
            + PRIMARY_MUSCLE_NAME_SQL + " AS primaryMuscleName, "
            + PRIMARY_GROUP_NAME_SQL + " AS primaryGroupName, "
            + PRIMARY_EQUIPMENT_NAME_SQL + " AS primaryEquipmentName, "
            + "(e.owner_user_id IS NOT NULL) AS custom"
            + " FROM exercise e"
            + " WHERE " + VISIBLE_SQL + " AND e.is_active = 1"
            + " AND (:likeQuery = '' OR e.search_text LIKE '%' || :likeQuery || '%' ESCAPE '\\')"
            + " AND (:muscleId IS NULL OR EXISTS ("
            + "     SELECT 1 FROM exercise_muscle em JOIN muscle m ON m.id = em.muscle_id"
            + "     WHERE em.exercise_id = e.id"
            + "       AND (m.id = :muscleId OR m.parent_id = :muscleId)"
            + "       AND (:roleScope = 'ANY' OR em.role = :roleScope)))"
            + " AND (:equipmentCount = 0 OR EXISTS ("
            + "     SELECT 1 FROM exercise_equipment ee"
            + "     WHERE ee.exercise_id = e.id AND ee.equipment_id IN (:equipmentIds)))"
            + " ORDER BY e.search_text")
    LiveData<List<ExerciseListRow>> observeLibrary(String likeQuery,
                                                   @Nullable String muscleId,
                                                   String roleScope,
                                                   List<String> equipmentIds,
                                                   int equipmentCount);

    @Nullable
    @Query("SELECT * FROM exercise e WHERE e.id = :id AND " + VISIBLE_SQL)
    ExerciseEntity findVisibleById(String id);

    @Query("SELECT m.id AS muscleId, m.name AS muscleName, p.name AS groupName,"
            + " em.role AS role, em.sort_order AS sortOrder"
            + " FROM exercise_muscle em JOIN muscle m ON m.id = em.muscle_id"
            + " LEFT JOIN muscle p ON p.id = m.parent_id"
            + " WHERE em.exercise_id = :exerciseId ORDER BY em.role, em.sort_order")
    List<ExerciseMuscleRow> findMuscles(String exerciseId);

    @Query("SELECT q.name FROM exercise_equipment ee JOIN equipment q ON q.id = ee.equipment_id"
            + " WHERE ee.exercise_id = :exerciseId ORDER BY ee.is_primary DESC, q.sort_order")
    List<String> findEquipmentNames(String exerciseId);

    @Query("SELECT e.id, e.name, e.tracking_type AS trackingType, e.load_basis AS loadBasis,"
            + " e.implement_count AS implementCount, e.laterality, "
            + PRIMARY_MUSCLE_NAME_SQL + " AS primaryMuscleName, "
            + PRIMARY_EQUIPMENT_CODE_SQL + " AS primaryEquipmentCode"
            + " FROM exercise e WHERE e.id IN (:ids) AND " + VISIBLE_SQL)
    List<ExerciseRefRow> findRefs(List<String> ids);

    @Nullable
    @Query("SELECT * FROM exercise WHERE id = :id AND owner_user_id = " + CURRENT_USER_ID_SQL
            + " AND deleted_at IS NULL")
    ExerciseEntity findOwnedById(String id);

    @Query("SELECT ee.equipment_id FROM exercise_equipment ee JOIN equipment q ON q.id = ee.equipment_id"
            + " WHERE ee.exercise_id = :exerciseId ORDER BY ee.is_primary DESC, q.sort_order")
    List<String> findEquipmentIds(String exerciseId);

    @Query("SELECT * FROM exercise WHERE code IS NOT NULL AND is_active = 1 AND deleted_at IS NULL")
    List<ExerciseEntity> findSystemExercisesWithCode();

    @Query("SELECT m.code FROM exercise_muscle em JOIN muscle m ON m.id = em.muscle_id"
            + " WHERE em.exercise_id = :exerciseId AND em.role = :role ORDER BY em.sort_order")
    List<String> findMuscleCodes(String exerciseId, MuscleRole role);

    @Query("SELECT q.code FROM exercise_equipment ee JOIN equipment q ON q.id = ee.equipment_id"
            + " WHERE ee.exercise_id = :exerciseId ORDER BY ee.is_primary DESC, q.sort_order")
    List<String> findEquipmentCodes(String exerciseId);

    @Insert
    void insertExercise(ExerciseEntity exercise);

    @Query("UPDATE exercise SET name = :name, aliases = :aliases, search_text = :searchText,"
            + " description = :description, instructions = :instructions, tips = :tips,"
            + " common_mistakes = :commonMistakes, notes = :notes, tracking_type = :trackingType,"
            + " load_basis = :loadBasis, implement_count = :implementCount, laterality = :laterality,"
            + " updated_at = :now, sync_status = 'PENDING'"
            + " WHERE id = :id AND owner_user_id = " + CURRENT_USER_ID_SQL
            + " AND deleted_at IS NULL")
    int updateOwnedExercise(String id,
                            String name,
                            @Nullable String aliases,
                            String searchText,
                            @Nullable String description,
                            @Nullable String instructions,
                            @Nullable String tips,
                            @Nullable String commonMistakes,
                            @Nullable String notes,
                            TrackingType trackingType,
                            LoadBasis loadBasis,
                            int implementCount,
                            Laterality laterality,
                            long now);

    @Query("DELETE FROM exercise_muscle WHERE exercise_id = :exerciseId")
    void deleteMuscles(String exerciseId);

    @Query("DELETE FROM exercise_equipment WHERE exercise_id = :exerciseId")
    void deleteEquipment(String exerciseId);

    @Insert
    void insertMuscles(List<ExerciseMuscleEntity> links);

    @Insert
    void insertEquipment(List<ExerciseEquipmentEntity> links);

    @Query("UPDATE exercise SET is_active = 0, deleted_at = :now, updated_at = :now,"
            + " sync_status = 'PENDING'"
            + " WHERE id = :id AND owner_user_id = " + CURRENT_USER_ID_SQL
            + " AND deleted_at IS NULL")
    int softDeleteOwned(String id, long now);
}
