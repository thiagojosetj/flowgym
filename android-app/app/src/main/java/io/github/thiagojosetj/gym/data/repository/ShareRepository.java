package io.github.thiagojosetj.gym.data.repository;

import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.dao.CatalogDao;
import io.github.thiagojosetj.gym.data.local.dao.ExerciseDao;
import io.github.thiagojosetj.gym.data.local.dao.RoutineDao;
import io.github.thiagojosetj.gym.data.local.dao.TemplateDao;
import io.github.thiagojosetj.gym.data.local.entity.EquipmentEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseEquipmentEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseMuscleEntity;
import io.github.thiagojosetj.gym.data.local.entity.MuscleEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineSlotEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStatus;
import io.github.thiagojosetj.gym.data.local.entity.TemplateExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.TemplateExerciseGroupEntity;
import io.github.thiagojosetj.gym.data.local.entity.TemplateSetEntity;
import io.github.thiagojosetj.gym.data.local.entity.TrainingTechniqueEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutTemplateEntity;
import io.github.thiagojosetj.gym.data.local.row.TemplateGroupRow;
import io.github.thiagojosetj.gym.data.prefs.SecureTokenStore;
import io.github.thiagojosetj.gym.data.prefs.SecureTokenStore.AuthSession;
import io.github.thiagojosetj.gym.data.remote.ApiException;
import io.github.thiagojosetj.gym.data.remote.FlowGymApiClient;
import io.github.thiagojosetj.gym.data.remote.FlowGymApiClient.AuthPayload;
import io.github.thiagojosetj.gym.data.remote.FlowGymApiClient.ResolvedShareRecord;
import io.github.thiagojosetj.gym.data.remote.FlowGymApiClient.ShareLinkRecord;
import io.github.thiagojosetj.gym.data.remote.ShareJsonCodec;
import io.github.thiagojosetj.gym.domain.model.MuscleRole;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.domain.technique.TechniqueScope;
import io.github.thiagojosetj.gym.domain.sharing.ShareImportPlanner;
import io.github.thiagojosetj.gym.domain.sharing.ShareImportPlanner.ImportPlan;
import io.github.thiagojosetj.gym.domain.sharing.ShareImportPlanner.NewCustomExercisePlan;
import io.github.thiagojosetj.gym.domain.sharing.ShareImportPlanner.PlannedExercise;
import io.github.thiagojosetj.gym.domain.sharing.ShareImportPlanner.PlannedGroup;
import io.github.thiagojosetj.gym.domain.sharing.ShareImportPlanner.PlannedRoutine;
import io.github.thiagojosetj.gym.domain.sharing.ShareImportPlanner.PlannedRoutineSlot;
import io.github.thiagojosetj.gym.domain.sharing.ShareImportPlanner.PlannedSet;
import io.github.thiagojosetj.gym.domain.sharing.ShareImportPlanner.PlannedTemplate;
import io.github.thiagojosetj.gym.domain.sharing.ShareImportPlanner.ShareImportPreview;
import io.github.thiagojosetj.gym.domain.sharing.ShareKind;
import io.github.thiagojosetj.gym.domain.sharing.ShareLinkParser;
import io.github.thiagojosetj.gym.domain.sharing.ShareSanitizer;
import io.github.thiagojosetj.gym.domain.sharing.SharedExerciseSpec;
import io.github.thiagojosetj.gym.domain.sharing.SharedGroupSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedRoutineSlotSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedRoutineSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedSetSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedTemplateExerciseSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedTemplateSnapshot;
import io.github.thiagojosetj.gym.domain.template.TemplateOrigin;
import io.github.thiagojosetj.gym.domain.util.IdGenerator;
import io.github.thiagojosetj.gym.domain.util.TextNormalizer;
import io.github.thiagojosetj.gym.service.SyncScheduler;

/**
 * Coordinates publishing, listing, revoking, resolving, and non-destructively importing shared
 * workout templates and routines (PRODUCT_SPEC §14, ADR-0047).
 */
public final class ShareRepository {

    public enum ShareFailure {
        AUTH_REQUIRED,
        INVALID_CODE,
        NOT_FOUND,
        REVOKED,
        EXPIRED,
        PAYLOAD_TOO_LARGE,
        ACTIVE_LIMIT_REACHED,
        RATE_LIMITED,
        OFFLINE,
        LOCAL_ITEM_NOT_FOUND,
        SERVER_ERROR
    }

    public static final class ShareException extends RuntimeException {
        public final ShareFailure failure;

        public ShareException(ShareFailure failure, String message) {
            super(message);
            this.failure = Objects.requireNonNull(failure, "failure");
        }

        public ShareException(ShareFailure failure, String message, Throwable cause) {
            super(message, cause);
            this.failure = Objects.requireNonNull(failure, "failure");
        }
    }

    public static final class ResolvedShare {
        public final ResolvedShareRecord remote;
        public final ShareImportPreview preview;

        public ResolvedShare(ResolvedShareRecord remote, ShareImportPreview preview) {
            this.remote = remote;
            this.preview = preview;
        }
    }

    public static final class ImportResult {
        public final ShareKind kind;
        public final String createdEntityId;
        public final String title;
        public final int createdCustomExerciseCount;

        public ImportResult(ShareKind kind, String createdEntityId, String title,
                            int createdCustomExerciseCount) {
            this.kind = kind;
            this.createdEntityId = createdEntityId;
            this.title = title;
            this.createdCustomExerciseCount = createdCustomExerciseCount;
        }
    }

    private final AppDatabase database;
    private final UserRepository users;
    private final TemplateDao templateDao;
    private final RoutineDao routineDao;
    private final ExerciseDao exerciseDao;
    private final CatalogDao catalogDao;
    private final SecureTokenStore tokenStore;
    private final FlowGymApiClient apiClient;
    private final SyncScheduler syncScheduler;
    private final AppExecutors executors;
    private final Clock clock;
    private final Supplier<ZoneId> zone;
    private final IdGenerator ids;

    public ShareRepository(
            AppDatabase database,
            UserRepository users,
            SecureTokenStore tokenStore,
            FlowGymApiClient apiClient,
            SyncScheduler syncScheduler,
            AppExecutors executors,
            Clock clock,
            Supplier<ZoneId> zone,
            IdGenerator ids) {
        this.database = database;
        this.users = users;
        this.templateDao = database.templateDao();
        this.routineDao = database.routineDao();
        this.exerciseDao = database.exerciseDao();
        this.catalogDao = database.catalogDao();
        this.tokenStore = tokenStore;
        this.apiClient = apiClient;
        this.syncScheduler = syncScheduler;
        this.executors = executors;
        this.clock = clock;
        this.zone = zone;
        this.ids = ids;
    }

    // ------------------------------------------------------------------ async UI entry points

    public void publishTemplate(
            String templateId,
            boolean includePlannedWeights,
            boolean includeNotes,
            @Nullable Integer expiresInDays,
            Consumer<ShareLinkRecord> onSuccess,
            Consumer<Throwable> onError) {
        executors.runOnDisk(
                () -> publishTemplateSync(templateId, includePlannedWeights, includeNotes, expiresInDays),
                onSuccess,
                onError);
    }

    public void publishRoutine(
            String routineId,
            boolean includePlannedWeights,
            boolean includeNotes,
            @Nullable Integer expiresInDays,
            Consumer<ShareLinkRecord> onSuccess,
            Consumer<Throwable> onError) {
        executors.runOnDisk(
                () -> publishRoutineSync(routineId, includePlannedWeights, includeNotes, expiresInDays),
                onSuccess,
                onError);
    }

    public void listActiveShares(
            @Nullable ShareKind kind,
            @Nullable String sourceId,
            Consumer<List<ShareLinkRecord>> onSuccess,
            Consumer<Throwable> onError) {
        executors.runOnDisk(() -> listActiveSharesSync(kind, sourceId), onSuccess, onError);
    }

    public void listAllMyShares(
            Consumer<List<ShareLinkRecord>> onSuccess,
            Consumer<Throwable> onError) {
        executors.runOnDisk(this::listAllMySharesSync, onSuccess, onError);
    }

    public void revokeShare(
            String shareId,
            Runnable onSuccess,
            Consumer<Throwable> onError) {
        executors.runOnDisk(() -> {
            revokeShareSync(shareId);
            return null;
        }, unused -> onSuccess.run(), onError);
    }

    public void resolveShare(
            String rawCodeOrLink,
            Consumer<ResolvedShare> onSuccess,
            Consumer<Throwable> onError) {
        executors.runOnDisk(() -> resolveShareSync(rawCodeOrLink), onSuccess, onError);
    }

    public void importResolved(
            ResolvedShare resolved,
            Consumer<ImportResult> onSuccess,
            Consumer<Throwable> onError) {
        executors.runOnDisk(() -> importResolvedSync(resolved), onSuccess, onError);
    }

    // ------------------------------------------------------------------ synchronous worker ops

    @WorkerThread
    public ShareLinkRecord publishTemplateSync(
            String templateId,
            boolean includePlannedWeights,
            boolean includeNotes,
            @Nullable Integer expiresInDays) {
        WorkoutTemplateEntity entity = templateDao.findById(templateId);
        if (entity == null) {
            throw new ShareException(ShareFailure.LOCAL_ITEM_NOT_FOUND, "Workout template not found.");
        }
        Map<String, String> techniqueIdToCode = techniqueIdToCodeMap(entity.ownerUserId);
        SharedTemplateSnapshot raw = buildTemplateSnapshot(entity, techniqueIdToCode);
        SharedTemplateSnapshot sanitized = ShareSanitizer.sanitizeTemplate(
                raw, includePlannedWeights, includeNotes);
        return executeAuthenticated((baseUrl, accessToken) -> {
            try {
                JSONObject body = ShareJsonCodec.encodeCreateTemplateRequest(
                        sanitized, includePlannedWeights, includeNotes, expiresInDays);
                return apiClient.createShare(baseUrl, accessToken, body);
            } catch (JSONException e) {
                throw new ShareException(ShareFailure.SERVER_ERROR, "Failed to encode share payload.", e);
            }
        });
    }

    @WorkerThread
    public ShareLinkRecord publishRoutineSync(
            String routineId,
            boolean includePlannedWeights,
            boolean includeNotes,
            @Nullable Integer expiresInDays) {
        RoutineEntity routine = routineDao.findById(routineId);
        if (routine == null) {
            throw new ShareException(ShareFailure.LOCAL_ITEM_NOT_FOUND, "Routine not found.");
        }
        List<RoutineSlotEntity> slotEntities = routineDao.findSlots(routineId);
        if (slotEntities.isEmpty()) {
            throw new ShareException(ShareFailure.LOCAL_ITEM_NOT_FOUND, "Routine has no slots.");
        }
        Map<String, String> techniqueIdToCode = techniqueIdToCodeMap(routine.ownerUserId);
        Map<String, Integer> templateIndexById = new LinkedHashMap<>();
        List<SharedTemplateSnapshot> templates = new ArrayList<>();
        List<SharedRoutineSlotSnapshot> slots = new ArrayList<>(slotEntities.size());

        for (RoutineSlotEntity slot : slotEntities) {
            Integer templateIndex = null;
            if (slot.templateId != null) {
                templateIndex = templateIndexById.get(slot.templateId);
                if (templateIndex == null) {
                    WorkoutTemplateEntity tpl = templateDao.findById(slot.templateId);
                    if (tpl == null) {
                        throw new ShareException(
                                ShareFailure.LOCAL_ITEM_NOT_FOUND,
                                "Referenced template is missing or deleted.");
                    }
                    templateIndex = templates.size();
                    templateIndexById.put(slot.templateId, templateIndex);
                    templates.add(buildTemplateSnapshot(tpl, techniqueIdToCode));
                }
            }
            slots.add(new SharedRoutineSlotSnapshot(slot.dayIndex, templateIndex, slot.label));
        }

        SharedRoutineSnapshot raw = new SharedRoutineSnapshot(
                routine.id, routine.name, routine.kind, slots, templates);
        SharedRoutineSnapshot sanitized = ShareSanitizer.sanitizeRoutine(
                raw, includePlannedWeights, includeNotes);

        return executeAuthenticated((baseUrl, accessToken) -> {
            try {
                JSONObject body = ShareJsonCodec.encodeCreateRoutineRequest(
                        sanitized, includePlannedWeights, includeNotes, expiresInDays);
                return apiClient.createShare(baseUrl, accessToken, body);
            } catch (JSONException e) {
                throw new ShareException(ShareFailure.SERVER_ERROR, "Failed to encode routine share.", e);
            }
        });
    }

    @WorkerThread
    public List<ShareLinkRecord> listActiveSharesSync(
            @Nullable ShareKind kind,
            @Nullable String sourceId) {
        List<ShareLinkRecord> all = executeAuthenticated(
                (baseUrl, accessToken) -> apiClient.listShares(baseUrl, accessToken, kind, sourceId));
        List<ShareLinkRecord> active = new ArrayList<>(all.size());
        Instant now = clock.instant();
        for (ShareLinkRecord item : all) {
            if (item.isActive(now)) {
                active.add(item);
            }
        }
        return active;
    }

    /**
     * Lists every share link created by the authenticated account (active, expired, and revoked)
     * without silently discarding inactive items.
     */
    @WorkerThread
    public List<ShareLinkRecord> listAllMySharesSync() {
        List<ShareLinkRecord> all = executeAuthenticated(
                (baseUrl, accessToken) -> apiClient.listShares(baseUrl, accessToken, null, null));
        return Collections.unmodifiableList(new ArrayList<>(all));
    }

    @WorkerThread
    public void revokeShareSync(String shareId) {
        executeAuthenticated((baseUrl, accessToken) -> {
            apiClient.revokeShare(baseUrl, accessToken, shareId);
            return null;
        });
    }

    @WorkerThread
    public ResolvedShare resolveShareSync(String rawCodeOrLink) {
        String normalized = ShareLinkParser.normalizeCodeOrToken(rawCodeOrLink);
        if (normalized == null) {
            throw new ShareException(ShareFailure.INVALID_CODE, "Invalid share code or link.");
        }
        AuthSession session = tokenStore.load();
        String baseUrl = session != null ? session.serverBaseUrl : FlowGymApiClient.DEFAULT_BASE_URL;
        ResolvedShareRecord remote;
        try {
            // Public endpoint: omit accessToken so an expired local token never causes 401.
            remote = apiClient.resolveShare(baseUrl, null, normalized);
        } catch (ApiException e) {
            throw mapApiException(e);
        } catch (IOException e) {
            throw new ShareException(ShareFailure.OFFLINE, "Network unavailable.", e);
        }

        Set<String> knownCatalogCodes = new HashSet<>();
        for (ExerciseEntity ex : exerciseDao.findSystemExercisesWithCode()) {
            if (ex.code != null) {
                knownCatalogCodes.add(ex.code);
            }
        }
        ShareImportPreview preview;
        if (remote.kind == ShareKind.WORKOUT_TEMPLATE && remote.template != null) {
            preview = ShareImportPlanner.previewTemplate(
                    remote.template, knownCatalogCodes, remote.includePlannedWeights, remote.includeNotes);
        } else if (remote.kind == ShareKind.ROUTINE && remote.routine != null) {
            preview = ShareImportPlanner.previewRoutine(
                    remote.routine, knownCatalogCodes, remote.includePlannedWeights, remote.includeNotes);
        } else {
            throw new ShareException(ShareFailure.SERVER_ERROR, "Malformed shared payload.");
        }
        return new ResolvedShare(remote, preview);
    }

    @WorkerThread
    public ImportResult importResolvedSync(ResolvedShare resolved) {
        Objects.requireNonNull(resolved, "resolved is required");
        ResolvedShareRecord remote = resolved.remote;
        ImportResult result = database.runInTransaction(() -> {
            String ownerId = users.ensureCurrentUser();
            long now = clock.millis();

            Map<String, String> catalogCodeToExerciseId = new HashMap<>();
            for (ExerciseEntity ex : exerciseDao.findSystemExercisesWithCode()) {
                if (ex.code != null) {
                    catalogCodeToExerciseId.put(ex.code, ex.id);
                }
            }
            Map<String, String> muscleCodeToId = new LinkedHashMap<>();
            String fallbackMuscleId = null;
            for (MuscleEntity muscle : catalogDao.findAllMuscles()) {
                muscleCodeToId.put(muscle.code, muscle.id);
                if (fallbackMuscleId == null) {
                    fallbackMuscleId = muscle.id;
                }
            }
            Map<String, String> equipmentCodeToId = new HashMap<>();
            for (EquipmentEntity eq : catalogDao.findAllEquipment()) {
                equipmentCodeToId.put(eq.code, eq.id);
            }
            Map<TechniqueScope, Map<String, String>> techniqueIdsByScope =
                    techniqueIdsByScope(ownerId);

            ImportPlan plan;
            if (remote.kind == ShareKind.WORKOUT_TEMPLATE && remote.template != null) {
                plan = ShareImportPlanner.planTemplateImport(remote.template, catalogCodeToExerciseId, ids);
            } else if (remote.kind == ShareKind.ROUTINE && remote.routine != null) {
                plan = ShareImportPlanner.planRoutineImport(remote.routine, catalogCodeToExerciseId, ids);
            } else {
                throw new ShareException(ShareFailure.SERVER_ERROR, "Malformed shared payload.");
            }

            for (NewCustomExercisePlan customPlan : plan.newCustomExercises()) {
                insertCustomExercise(ownerId, customPlan, muscleCodeToId, fallbackMuscleId,
                        equipmentCodeToId, now);
            }

            int nextSortOrder = templateDao.maxSortOrder(ownerId);
            for (PlannedTemplate plannedTemplate : plan.templates()) {
                nextSortOrder++;
                insertPlannedTemplate(ownerId, plannedTemplate, nextSortOrder, techniqueIdsByScope, now);
            }

            String createdId;
            if (plan.kind() == ShareKind.ROUTINE && plan.routine() != null) {
                insertPlannedRoutine(ownerId, plan.routine(), now);
                createdId = plan.routine().newRoutineId();
            } else {
                createdId = plan.templates().get(0).newTemplateId();
            }

            return new ImportResult(
                    plan.kind(),
                    createdId,
                    resolved.preview.title(),
                    plan.newCustomExercises().size());
        });

        syncScheduler.enqueueIfSignedIn();
        return result;
    }

    // ------------------------------------------------------------------ private helpers

    private SharedTemplateSnapshot buildTemplateSnapshot(
            WorkoutTemplateEntity entity,
            Map<String, String> techniqueIdToCode) {
        List<TemplateGroupRow> groupRows = templateDao.findGroups(entity.id);
        List<SharedGroupSnapshot> groups = new ArrayList<>(groupRows.size());
        Map<String, Integer> groupPosById = new HashMap<>();
        for (int i = 0; i < groupRows.size(); i++) {
            TemplateGroupRow g = groupRows.get(i);
            groupPosById.put(g.id, i);
            groups.add(new SharedGroupSnapshot(
                    g.label,
                    g.techniqueCode,
                    Math.max(0, g.restAfterRoundSeconds),
                    i));
        }

        List<TemplateExerciseEntity> exEntities = templateDao.findExerciseEntities(entity.id);
        List<TemplateSetEntity> allSets = templateDao.findSets(entity.id);
        Map<String, List<TemplateSetEntity>> setsByExId = new HashMap<>();
        for (TemplateSetEntity s : allSets) {
            setsByExId.computeIfAbsent(s.templateExerciseId, k -> new ArrayList<>()).add(s);
        }

        List<SharedTemplateExerciseSnapshot> exercises = new ArrayList<>(exEntities.size());
        for (int i = 0; i < exEntities.size(); i++) {
            TemplateExerciseEntity ex = exEntities.get(i);
            ExerciseEntity exerciseEntity = database.syncDao().findExerciseAny(ex.exerciseId);
            if (exerciseEntity == null) {
                throw new ShareException(ShareFailure.LOCAL_ITEM_NOT_FOUND, "Exercise missing for template.");
            }
            List<String> primaryMuscles = exerciseDao.findMuscleCodes(exerciseEntity.id, MuscleRole.PRIMARY);
            List<String> secondaryMuscles = exerciseDao.findMuscleCodes(exerciseEntity.id, MuscleRole.SECONDARY);
            List<String> equipment = exerciseDao.findEquipmentCodes(exerciseEntity.id);
            SharedExerciseSpec spec = new SharedExerciseSpec(
                    exerciseEntity.code,
                    exerciseEntity.name,
                    exerciseEntity.trackingType,
                    exerciseEntity.loadBasis,
                    exerciseEntity.implementCount,
                    exerciseEntity.laterality,
                    primaryMuscles,
                    secondaryMuscles,
                    equipment,
                    exerciseEntity.description,
                    exerciseEntity.instructions,
                    exerciseEntity.tips,
                    exerciseEntity.commonMistakes);

            List<TemplateSetEntity> setEntities = setsByExId.getOrDefault(ex.id, Collections.emptyList());
            List<SharedSetSnapshot> sets = new ArrayList<>(setEntities.size());
            for (int j = 0; j < setEntities.size(); j++) {
                TemplateSetEntity s = setEntities.get(j);
                Long safeWeight = s.targetWeightGrams != null
                        && s.targetWeightGrams >= -Weight.MAX_ABS_GRAMS
                        && s.targetWeightGrams <= Weight.MAX_ABS_GRAMS
                        ? s.targetWeightGrams
                        : null;
                Integer safeRepsMin = s.targetRepsMin;
                Integer safeRepsMax = s.targetRepsMax;
                if ((safeRepsMin != null && safeRepsMin < 0)
                        || (safeRepsMax != null && safeRepsMax < 0)
                        || (safeRepsMin != null && safeRepsMax != null && safeRepsMin > safeRepsMax)) {
                    safeRepsMin = null;
                    safeRepsMax = null;
                }
                Integer safeDuration = s.targetDurationSeconds != null && s.targetDurationSeconds >= 0
                        ? s.targetDurationSeconds
                        : null;
                Integer safeRest = s.restSeconds != null && s.restSeconds >= 0
                        ? s.restSeconds
                        : null;
                sets.add(new SharedSetSnapshot(
                        j,
                        safeRepsMin,
                        safeRepsMax,
                        safeWeight,
                        safeDuration,
                        safeRest,
                        s.techniqueId == null ? null : techniqueIdToCode.get(s.techniqueId)));
            }
            if (sets.isEmpty()) {
                throw new ShareException(ShareFailure.LOCAL_ITEM_NOT_FOUND, "Exercise without sets.");
            }
            exercises.add(new SharedTemplateExerciseSnapshot(
                    i,
                    ex.groupId == null ? null : groupPosById.get(ex.groupId),
                    Math.max(0, ex.restSeconds),
                    ex.notes,
                    ex.sideMode,
                    ex.techniqueId == null ? null : techniqueIdToCode.get(ex.techniqueId),
                    spec,
                    sets));
        }
        return new SharedTemplateSnapshot(
                entity.id,
                entity.name,
                entity.description,
                entity.notes,
                groups,
                exercises);
    }

    private void insertCustomExercise(
            String ownerId,
            NewCustomExercisePlan plan,
            Map<String, String> muscleCodeToId,
            @Nullable String fallbackMuscleId,
            Map<String, String> equipmentCodeToId,
            long now) {
        SharedExerciseSpec spec = plan.spec();
        ExerciseEntity entity = new ExerciseEntity();
        entity.id = plan.newExerciseId();
        entity.ownerUserId = ownerId;
        entity.code = null;
        entity.name = spec.name();
        entity.aliases = null;
        entity.searchText = TextNormalizer.normalize(spec.name());
        entity.description = spec.description();
        entity.instructions = spec.instructions();
        entity.tips = spec.tips();
        entity.commonMistakes = spec.commonMistakes();
        entity.notes = null;
        entity.trackingType = spec.trackingType();
        entity.loadBasis = spec.loadBasis();
        entity.implementCount = spec.implementCount();
        entity.laterality = spec.laterality();
        entity.isActive = true;
        entity.createdAt = now;
        entity.updatedAt = now;
        entity.deletedAt = null;
        entity.syncStatus = SyncStatus.PENDING;
        entity.serverVersion = null;
        exerciseDao.insertExercise(entity);

        List<ExerciseMuscleEntity> muscles = new ArrayList<>();
        Set<String> usedMuscleIds = new HashSet<>();
        int primaryOrder = 0;
        for (String code : spec.primaryMuscleCodes()) {
            String mId = muscleCodeToId.get(code);
            if (mId != null && usedMuscleIds.add(mId)) {
                muscles.add(new ExerciseMuscleEntity(entity.id, mId, MuscleRole.PRIMARY, primaryOrder++));
            }
        }
        if (primaryOrder == 0 && fallbackMuscleId != null && usedMuscleIds.add(fallbackMuscleId)) {
            muscles.add(new ExerciseMuscleEntity(entity.id, fallbackMuscleId, MuscleRole.PRIMARY, 0));
        }
        int secondaryOrder = 0;
        for (String code : spec.secondaryMuscleCodes()) {
            String mId = muscleCodeToId.get(code);
            if (mId != null && usedMuscleIds.add(mId)) {
                muscles.add(new ExerciseMuscleEntity(entity.id, mId, MuscleRole.SECONDARY, secondaryOrder++));
            }
        }
        if (!muscles.isEmpty()) {
            exerciseDao.insertMuscles(muscles);
        }

        List<ExerciseEquipmentEntity> equipment = new ArrayList<>();
        Set<String> usedEquipmentIds = new HashSet<>();
        for (int i = 0; i < spec.equipmentCodes().size(); i++) {
            String eqId = equipmentCodeToId.get(spec.equipmentCodes().get(i));
            if (eqId != null && usedEquipmentIds.add(eqId)) {
                equipment.add(new ExerciseEquipmentEntity(entity.id, eqId, equipment.isEmpty()));
            }
        }
        if (!equipment.isEmpty()) {
            exerciseDao.insertEquipment(equipment);
        }
    }

    private void insertPlannedTemplate(
            String ownerId,
            PlannedTemplate planned,
            int sortOrder,
            Map<TechniqueScope, Map<String, String>> techniqueIdsByScope,
            long now) {
        WorkoutTemplateEntity root = new WorkoutTemplateEntity();
        root.id = planned.newTemplateId();
        root.ownerUserId = ownerId;
        root.name = planned.name();
        root.description = planned.description();
        root.notes = planned.notes();
        root.sortOrder = sortOrder;
        root.archivedAt = null;
        root.origin = planned.origin();
        root.originTemplateId = planned.originTemplateId();
        root.createdAt = now;
        root.updatedAt = now;
        root.deletedAt = null;
        root.syncStatus = SyncStatus.PENDING;
        root.serverVersion = null;

        List<TemplateExerciseGroupEntity> groups = new ArrayList<>(planned.groups().size());
        for (PlannedGroup g : planned.groups()) {
            TemplateExerciseGroupEntity ge = new TemplateExerciseGroupEntity();
            ge.id = g.newGroupId();
            ge.templateId = root.id;
            ge.label = g.label();
            ge.techniqueId = resolveTechniqueId(
                    techniqueIdsByScope, TechniqueScope.GROUP, g.techniqueCode());
            ge.restAfterRoundSeconds = g.restAfterRoundSeconds();
            ge.position = g.position();
            groups.add(ge);
        }

        List<TemplateExerciseEntity> exercises = new ArrayList<>(planned.exercises().size());
        List<TemplateSetEntity> sets = new ArrayList<>();
        for (PlannedExercise ex : planned.exercises()) {
            TemplateExerciseEntity ee = new TemplateExerciseEntity();
            ee.id = ex.newTemplateExerciseId();
            ee.templateId = root.id;
            ee.exerciseId = ex.resolvedExerciseId();
            ee.groupId = ex.groupPosition() != null
                    && ex.groupPosition() >= 0
                    && ex.groupPosition() < groups.size()
                    ? groups.get(ex.groupPosition()).id
                    : null;
            ee.position = ex.position();
            ee.restSeconds = ex.restSeconds();
            ee.notes = ex.notes();
            ee.sideMode = ex.sideMode();
            ee.techniqueId = resolveTechniqueId(
                    techniqueIdsByScope, TechniqueScope.EXERCISE, ex.techniqueCode());
            exercises.add(ee);

            for (PlannedSet s : ex.sets()) {
                TemplateSetEntity se = new TemplateSetEntity();
                se.id = s.newSetId();
                se.templateExerciseId = ee.id;
                se.position = s.position();
                se.targetRepsMin = s.targetRepsMin();
                se.targetRepsMax = s.targetRepsMax();
                se.targetWeightGrams = s.targetWeightGrams();
                se.targetDurationSeconds = s.targetDurationSeconds();
                se.restSeconds = s.restSeconds();
                se.techniqueId = resolveTechniqueId(
                        techniqueIdsByScope, TechniqueScope.SET, s.techniqueCode());
                sets.add(se);
            }
        }

        templateDao.insertImportedTemplate(root, groups, exercises, sets);
    }

    private void insertPlannedRoutine(String ownerId, PlannedRoutine planned, long now) {
        LocalDate anchor = clock.instant().atZone(zone.get()).toLocalDate();
        RoutineEntity routine = new RoutineEntity();
        routine.id = planned.newRoutineId();
        routine.ownerUserId = ownerId;
        routine.name = planned.name();
        routine.kind = planned.kind();
        routine.anchorDate = anchor.toString();
        routine.isActive = planned.activeOnImport();
        routine.reminderEnabled = false;
        routine.reminderTime = "07:00";
        routine.reminderLeadMinutes = 30;
        routine.createdAt = now;
        routine.updatedAt = now;
        routine.deletedAt = null;
        routine.syncStatus = SyncStatus.PENDING;
        routine.serverVersion = null;
        routineDao.insertRoutine(routine);

        List<RoutineSlotEntity> slots = new ArrayList<>(planned.slots().size());
        for (PlannedRoutineSlot s : planned.slots()) {
            RoutineSlotEntity slot = new RoutineSlotEntity();
            slot.id = s.newSlotId();
            slot.routineId = routine.id;
            slot.dayIndex = s.dayIndex();
            slot.templateId = s.newTemplateId();
            slot.label = s.label();
            slots.add(slot);
        }
        routineDao.insertSlots(slots);
    }

    private Map<String, String> techniqueIdToCodeMap(String ownerId) {
        Map<String, String> map = new HashMap<>();
        for (TrainingTechniqueEntity t : catalogDao.findAllTechniques()) {
            if (t.isActive && (t.ownerUserId == null || ownerId.equals(t.ownerUserId))) {
                map.put(t.id, t.code);
            }
        }
        return map;
    }

    private Map<TechniqueScope, Map<String, String>> techniqueIdsByScope(String ownerId) {
        Map<TechniqueScope, Map<String, String>> byScope = new EnumMap<>(TechniqueScope.class);
        for (TrainingTechniqueEntity t : catalogDao.findAllTechniques()) {
            if (!t.isActive || t.scope == null) {
                continue;
            }
            if (t.ownerUserId != null && !ownerId.equals(t.ownerUserId)) {
                continue;
            }
            byScope.computeIfAbsent(t.scope, k -> new HashMap<>()).put(t.code, t.id);
        }
        return byScope;
    }

    @Nullable
    private static String resolveTechniqueId(
            Map<TechniqueScope, Map<String, String>> byScope,
            TechniqueScope scope,
            @Nullable String code) {
        if (code == null) {
            return null;
        }
        Map<String, String> forScope = byScope.get(scope);
        return forScope == null ? null : forScope.get(code);
    }

    @FunctionalInterface
    private interface AuthenticatedCall<T> {
        T call(String baseUrl, String accessToken) throws IOException, ApiException;
    }

    private <T> T executeAuthenticated(AuthenticatedCall<T> call) {
        AuthSession session = tokenStore.load();
        String currentUserId = users.ensureCurrentUser();
        if (session == null || !currentUserId.equals(session.userId)) {
            throw new ShareException(ShareFailure.AUTH_REQUIRED, "Sign in to manage shared links.");
        }
        try {
            if (clock.millis() >= session.accessTokenExpiresAtMs) {
                session = refreshSession(session);
            }
            try {
                return call.call(session.serverBaseUrl, session.accessToken);
            } catch (ApiException e) {
                if (e.statusCode == 401) {
                    session = refreshSession(session);
                    return call.call(session.serverBaseUrl, session.accessToken);
                }
                throw mapApiException(e);
            }
        } catch (ApiException e) {
            throw mapApiException(e);
        } catch (IOException e) {
            throw new ShareException(ShareFailure.OFFLINE, "Network unavailable.", e);
        }
    }

    private AuthSession refreshSession(AuthSession current) throws IOException, ApiException {
        try {
            AuthPayload refreshed = apiClient.refresh(
                    current.serverBaseUrl, current.refreshToken, current.deviceLabel);
            AuthSession next = current.withTokens(
                    refreshed.accessToken, refreshed.refreshToken, refreshed.expiresAtMs);
            tokenStore.save(next);
            return next;
        } catch (ApiException e) {
            if (e.statusCode == 401 || e.statusCode == 403) {
                tokenStore.clear();
                throw new ShareException(ShareFailure.AUTH_REQUIRED, "Session expired.", e);
            }
            throw e;
        }
    }

    private static ShareException mapApiException(ApiException e) {
        if (e.statusCode == 401) {
            return new ShareException(ShareFailure.AUTH_REQUIRED, e.getMessage(), e);
        }
        if (e.statusCode == 404) {
            return new ShareException(ShareFailure.NOT_FOUND, e.getMessage(), e);
        }
        if (e.statusCode == 410) {
            if ("SHARE_REVOKED".equals(e.errorCode)) {
                return new ShareException(ShareFailure.REVOKED, e.getMessage(), e);
            }
            return new ShareException(ShareFailure.EXPIRED, e.getMessage(), e);
        }
        if (e.statusCode == 413 || "SHARE_PAYLOAD_TOO_LARGE".equals(e.errorCode)) {
            return new ShareException(ShareFailure.PAYLOAD_TOO_LARGE, e.getMessage(), e);
        }
        if (e.statusCode == 429) {
            if ("ACTIVE_SHARE_LIMIT_REACHED".equals(e.errorCode)) {
                return new ShareException(ShareFailure.ACTIVE_LIMIT_REACHED, e.getMessage(), e);
            }
            return new ShareException(ShareFailure.RATE_LIMITED, e.getMessage(), e);
        }
        return new ShareException(ShareFailure.SERVER_ERROR, e.getMessage(), e);
    }
}
