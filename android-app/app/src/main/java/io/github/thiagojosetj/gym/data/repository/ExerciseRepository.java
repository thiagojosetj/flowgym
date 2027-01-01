package io.github.thiagojosetj.gym.data.repository;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.Transformations;

import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.SqlLike;
import io.github.thiagojosetj.gym.data.local.dao.CatalogDao;
import io.github.thiagojosetj.gym.data.local.dao.ExerciseDao;
import io.github.thiagojosetj.gym.data.local.entity.EquipmentEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseEquipmentEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseMuscleEntity;
import io.github.thiagojosetj.gym.data.local.entity.MuscleEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStatus;
import io.github.thiagojosetj.gym.data.local.row.ExerciseListRow;
import io.github.thiagojosetj.gym.data.local.row.ExerciseMuscleRow;
import io.github.thiagojosetj.gym.data.local.row.ExerciseRefRow;
import io.github.thiagojosetj.gym.domain.library.CustomExerciseDraft;
import io.github.thiagojosetj.gym.domain.library.Equipment;
import io.github.thiagojosetj.gym.domain.library.ExerciseDetail;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.library.MuscleGroup;
import io.github.thiagojosetj.gym.domain.library.MuscleLink;
import io.github.thiagojosetj.gym.domain.library.MuscleNode;
import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.MuscleRole;
import io.github.thiagojosetj.gym.domain.model.TrackingType;
import io.github.thiagojosetj.gym.domain.template.ExerciseRef;

/** The exercise library: the only way UI code reads or writes exercises, muscles and equipment. */
public final class ExerciseRepository {

    /** Thrown when a custom exercise does not exist, was deleted, or belongs to the system/another user. */
    public static final class ExerciseNotFoundException extends Exception {
        public ExerciseNotFoundException(String exerciseId) {
            super("Custom exercise not found: " + exerciseId);
        }
    }

    private final AppDatabase database;
    private final ExerciseDao exerciseDao;
    private final CatalogDao catalogDao;
    private final UserRepository users;
    private final AppExecutors executors;
    private final Clock clock;

    public ExerciseRepository(AppDatabase database, UserRepository users, AppExecutors executors,
                              Clock clock) {
        this.database = database;
        this.exerciseDao = database.exerciseDao();
        this.catalogDao = database.catalogDao();
        this.users = users;
        this.executors = executors;
        this.clock = clock;
    }

    public LiveData<List<MuscleGroup>> observeMuscleGroups() {
        return Transformations.map(catalogDao.observeMuscles(), entities -> {
            List<MuscleNode> nodes = new ArrayList<>(entities.size());
            for (MuscleEntity m : entities) {
                nodes.add(new MuscleNode(m.id, m.code, m.name, m.parentId, m.sortOrder));
            }
            return MuscleGroup.fromNodes(nodes);
        });
    }

    public LiveData<List<Equipment>> observeEquipment() {
        return Transformations.map(catalogDao.observeEquipment(), entities -> {
            List<Equipment> result = new ArrayList<>(entities.size());
            for (EquipmentEntity e : entities) {
                result.add(new Equipment(e.id, e.code, e.name));
            }
            return result;
        });
    }

    /** Re-emits automatically whenever the catalog (or the user's custom exercises) change. */
    public LiveData<List<ExerciseSummary>> observeLibrary(ExerciseFilter filter) {
        List<String> equipmentIds = new ArrayList<>(filter.equipmentIds());
        LiveData<List<ExerciseListRow>> rows = exerciseDao.observeLibrary(
                SqlLike.escape(filter.normalizedQuery()),
                filter.effectiveMuscleId(),
                filter.roleScope().name(),
                equipmentIds,
                equipmentIds.size());
        return Transformations.map(rows, list -> {
            List<ExerciseSummary> result = new ArrayList<>(list.size());
            for (ExerciseListRow r : list) {
                result.add(new ExerciseSummary(r.id, r.name, r.primaryMuscleName, r.primaryGroupName,
                        r.primaryEquipmentName, r.custom));
            }
            return result;
        });
    }

    /** Loads one exercise; delivers null when it does not exist (or is not visible to this user). */
    public void loadDetail(String exerciseId, Consumer<ExerciseDetail> onResult, Consumer<Throwable> onError) {
        executors.runOnDisk(() -> {
            ExerciseEntity e = exerciseDao.findVisibleById(exerciseId);
            if (e == null) {
                return null;
            }
            List<MuscleLink> primary = new ArrayList<>();
            List<MuscleLink> secondary = new ArrayList<>();
            for (ExerciseMuscleRow row : exerciseDao.findMuscles(exerciseId)) {
                MuscleLink link = new MuscleLink(row.muscleId, row.muscleName, row.groupName);
                (row.role == MuscleRole.PRIMARY ? primary : secondary).add(link);
            }
            return new ExerciseDetail(e.id, e.name, e.description, ExerciseDetail.splitSteps(e.instructions),
                    e.tips, e.commonMistakes, e.notes, e.trackingType, e.loadBasis, e.implementCount,
                    e.laterality, primary, secondary, exerciseDao.findEquipmentNames(exerciseId),
                    e.ownerUserId != null, e.ownerUserId == null ? e.code : null);
        }, onResult, onError);
    }

    /** Loads an owned custom exercise as an editable draft; fails for system or foreign exercises. */
    public void loadDraft(String exerciseId, Consumer<CustomExerciseDraft> onResult,
                          Consumer<Throwable> onError) {
        executors.runOnDisk(() -> {
            ExerciseEntity e = exerciseDao.findOwnedById(exerciseId);
            if (e == null) {
                throw new ExerciseNotFoundException(exerciseId);
            }
            List<String> primaryIds = new ArrayList<>();
            List<String> secondaryIds = new ArrayList<>();
            for (ExerciseMuscleRow row : exerciseDao.findMuscles(exerciseId)) {
                (row.role == MuscleRole.PRIMARY ? primaryIds : secondaryIds).add(row.muscleId);
            }
            return CustomExerciseDraft.existing(
                    e.id, e.name, e.aliases, e.description, e.instructions, e.tips,
                    e.commonMistakes, e.notes, e.trackingType, e.loadBasis, e.implementCount,
                    e.laterality, primaryIds, secondaryIds, exerciseDao.findEquipmentIds(exerciseId));
        }, onResult, onError);
    }

    /**
     * Saves a custom exercise in one transaction. The caller must have validated {@code draft};
     * an invalid draft is a programming error.
     *
     * <p>Threading: {@code draft} is snapshotted into immutable values on the calling thread before
     * hopping to the disk thread, so UI edits never race with persistence.
     */
    public void save(CustomExerciseDraft draft, Consumer<String> onSaved, Consumer<Throwable> onError) {
        List<CustomExerciseDraft.Error> errors = draft.validate();
        if (!errors.isEmpty()) {
            throw new IllegalStateException("Invalid custom exercise draft: " + errors);
        }
        Snapshot snapshot = Snapshot.from(draft);
        executors.runOnDisk(() -> {
            long now = clock.millis();
            boolean persisted = database.runInTransaction(() -> {
                if (snapshot.isNew) {
                    ExerciseEntity entity = new ExerciseEntity();
                    entity.id = snapshot.id;
                    entity.ownerUserId = users.requireCurrentUserId();
                    entity.code = null;
                    entity.name = snapshot.name;
                    entity.aliases = snapshot.aliases;
                    entity.searchText = snapshot.searchText;
                    entity.description = snapshot.description;
                    entity.instructions = snapshot.instructions;
                    entity.tips = snapshot.tips;
                    entity.commonMistakes = snapshot.commonMistakes;
                    entity.notes = snapshot.notes;
                    entity.trackingType = snapshot.trackingType;
                    entity.loadBasis = snapshot.loadBasis;
                    entity.implementCount = snapshot.implementCount;
                    entity.laterality = snapshot.laterality;
                    entity.isActive = true;
                    entity.createdAt = now;
                    entity.updatedAt = now;
                    entity.syncStatus = SyncStatus.PENDING;
                    exerciseDao.insertExercise(entity);
                } else {
                    int updated = exerciseDao.updateOwnedExercise(
                            snapshot.id, snapshot.name, snapshot.aliases, snapshot.searchText,
                            snapshot.description, snapshot.instructions, snapshot.tips,
                            snapshot.commonMistakes, snapshot.notes, snapshot.trackingType,
                            snapshot.loadBasis, snapshot.implementCount, snapshot.laterality, now);
                    if (updated == 0) {
                        return false;
                    }
                    exerciseDao.deleteMuscles(snapshot.id);
                    exerciseDao.deleteEquipment(snapshot.id);
                }
                List<ExerciseMuscleEntity> muscles = snapshot.muscleEntities();
                if (!muscles.isEmpty()) {
                    exerciseDao.insertMuscles(muscles);
                }
                List<ExerciseEquipmentEntity> equipment = snapshot.equipmentEntities();
                if (!equipment.isEmpty()) {
                    exerciseDao.insertEquipment(equipment);
                }
                return true;
            });
            if (!persisted) {
                throw new ExerciseNotFoundException(snapshot.id);
            }
            return snapshot.id;
        }, onSaved, onError);
    }

    /**
     * Logical delete of an owned custom exercise.
     *
     * <p>Muscles and equipment links are kept intentionally: templates and finished sessions
     * retain FKs to the exercise, and per-muscle statistics (PRG-04) keep counting past sets.
     */
    public void delete(String exerciseId, Consumer<Boolean> onResult, Consumer<Throwable> onError) {
        executors.runOnDisk(() -> exerciseDao.softDeleteOwned(exerciseId, clock.millis()) > 0,
                onResult, onError);
    }

    /**
     * Loads template references for the given exercises, in the requested order. Ids that no
     * longer exist are skipped.
     */
    public void loadRefs(List<String> exerciseIds, Consumer<List<ExerciseRef>> onResult,
                         Consumer<Throwable> onError) {
        List<String> requested = new ArrayList<>(exerciseIds);
        executors.runOnDisk(() -> {
            Map<String, ExerciseRef> byId = new HashMap<>();
            for (ExerciseRefRow row : exerciseDao.findRefs(requested)) {
                byId.put(row.id, TemplateMapper.toRef(row));
            }
            List<ExerciseRef> ordered = new ArrayList<>(requested.size());
            for (String id : requested) {
                ExerciseRef ref = byId.get(id);
                if (ref != null) {
                    ordered.add(ref);
                }
            }
            return ordered;
        }, onResult, onError);
    }

    private record Snapshot(
            String id,
            boolean isNew,
            String name,
            String aliases,
            String searchText,
            String description,
            String instructions,
            String tips,
            String commonMistakes,
            String notes,
            TrackingType trackingType,
            LoadBasis loadBasis,
            int implementCount,
            Laterality laterality,
            List<String> primaryMuscleIds,
            List<String> secondaryMuscleIds,
            List<String> equipmentIds) {

        static Snapshot from(CustomExerciseDraft d) {
            return new Snapshot(
                    d.id(), d.isNew(), d.name(), d.aliases(), d.searchText(),
                    d.description(), d.instructions(), d.tips(), d.commonMistakes(), d.notes(),
                    d.trackingType(), d.effectiveLoadBasis(), d.effectiveImplementCount(),
                    d.laterality(), new ArrayList<>(d.primaryMuscleIds()),
                    new ArrayList<>(d.secondaryMuscleIds()), new ArrayList<>(d.equipmentIds()));
        }

        List<ExerciseMuscleEntity> muscleEntities() {
            List<ExerciseMuscleEntity> out = new ArrayList<>(primaryMuscleIds.size() + secondaryMuscleIds.size());
            int order = 0;
            for (String muscleId : primaryMuscleIds) {
                out.add(new ExerciseMuscleEntity(id, muscleId, MuscleRole.PRIMARY, order++));
            }
            for (String muscleId : secondaryMuscleIds) {
                out.add(new ExerciseMuscleEntity(id, muscleId, MuscleRole.SECONDARY, order++));
            }
            return out;
        }

        List<ExerciseEquipmentEntity> equipmentEntities() {
            List<ExerciseEquipmentEntity> out = new ArrayList<>(equipmentIds.size());
            for (int i = 0; i < equipmentIds.size(); i++) {
                out.add(new ExerciseEquipmentEntity(id, equipmentIds.get(i), i == 0));
            }
            return out;
        }
    }
}
