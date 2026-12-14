package io.github.thiagojosetj.gym.data.sync;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.thiagojosetj.gym.data.local.dao.SyncDao;
import io.github.thiagojosetj.gym.data.local.entity.BodyMeasurementEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricValueEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseEquipmentEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseMuscleEntity;
import io.github.thiagojosetj.gym.data.local.entity.GoalEntity;
import io.github.thiagojosetj.gym.data.local.entity.PersonalRecordEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineAdjustmentEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineSlotEntity;
import io.github.thiagojosetj.gym.data.local.entity.SessionExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.SessionExerciseGroupEntity;
import io.github.thiagojosetj.gym.data.local.entity.SessionPauseEntity;
import io.github.thiagojosetj.gym.data.local.entity.SetLogEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStatus;
import io.github.thiagojosetj.gym.data.local.entity.TemplateExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.TemplateExerciseGroupEntity;
import io.github.thiagojosetj.gym.data.local.entity.TemplateSetEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserAchievementEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserSettingEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutSessionEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutTemplateEntity;
import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.MuscleRole;
import io.github.thiagojosetj.gym.domain.model.SideMode;
import io.github.thiagojosetj.gym.domain.model.TrackingType;
import io.github.thiagojosetj.gym.domain.progress.PersonalRecordType;
import io.github.thiagojosetj.gym.domain.routine.GoalKind;
import io.github.thiagojosetj.gym.domain.routine.RoutineAdjustment;
import io.github.thiagojosetj.gym.domain.routine.RoutineKind;
import io.github.thiagojosetj.gym.domain.session.SessionStatus;
import io.github.thiagojosetj.gym.domain.session.SetStatus;
import io.github.thiagojosetj.gym.domain.sync.SyncConflictRules;
import io.github.thiagojosetj.gym.domain.template.TemplateOrigin;
import io.github.thiagojosetj.gym.domain.util.IdGenerator;

/**
 * Serializes and hydrates all 10 synced types (roots + children with preserved UUIDs) between
 * Room entities and JSON aggregate payloads (docs/SYNC.md §3).
 */
public final class SyncAggregateCodec {

    private SyncAggregateCodec() {
    }

    // ------------------------------------------------------------------ WorkoutTemplate

    public static JSONObject encodeTemplate(SyncDao dao, WorkoutTemplateEntity root) throws JSONException {
        JSONObject json = new JSONObject();
        json.put("id", root.id);
        json.put("name", root.name);
        putNullableString(json, "description", root.description);
        putNullableString(json, "notes", root.notes);
        json.put("sortOrder", root.sortOrder);
        putNullableLong(json, "archivedAt", root.archivedAt);
        json.put("origin", root.origin.name());
        putNullableString(json, "originTemplateId", root.originTemplateId);
        json.put("createdAt", root.createdAt);
        json.put("updatedAt", root.updatedAt);
        putNullableLong(json, "deletedAt", root.deletedAt);

        JSONArray groups = new JSONArray();
        for (TemplateExerciseGroupEntity g : dao.findTemplateGroups(root.id)) {
            JSONObject obj = new JSONObject();
            obj.put("id", g.id);
            obj.put("label", g.label);
            putNullableString(obj, "techniqueId", g.techniqueId);
            obj.put("restAfterRoundSeconds", g.restAfterRoundSeconds);
            obj.put("position", g.position);
            groups.put(obj);
        }
        json.put("groups", groups);

        JSONArray exercises = new JSONArray();
        for (TemplateExerciseEntity ex : dao.findTemplateExercises(root.id)) {
            JSONObject obj = new JSONObject();
            obj.put("id", ex.id);
            obj.put("exerciseId", ex.exerciseId);
            putNullableString(obj, "groupId", ex.groupId);
            obj.put("position", ex.position);
            obj.put("restSeconds", ex.restSeconds);
            putNullableString(obj, "notes", ex.notes);
            obj.put("sideMode", ex.sideMode.name());
            putNullableString(obj, "techniqueId", ex.techniqueId);
            exercises.put(obj);
        }
        json.put("exercises", exercises);

        JSONArray sets = new JSONArray();
        for (TemplateSetEntity s : dao.findTemplateSets(root.id)) {
            JSONObject obj = new JSONObject();
            obj.put("id", s.id);
            obj.put("templateExerciseId", s.templateExerciseId);
            obj.put("position", s.position);
            putNullableInt(obj, "targetRepsMin", s.targetRepsMin);
            putNullableInt(obj, "targetRepsMax", s.targetRepsMax);
            putNullableLong(obj, "targetWeightGrams", s.targetWeightGrams);
            putNullableInt(obj, "targetDurationSeconds", s.targetDurationSeconds);
            putNullableInt(obj, "restSeconds", s.restSeconds);
            putNullableString(obj, "techniqueId", s.techniqueId);
            sets.put(obj);
        }
        json.put("sets", sets);
        return json;
    }

    public static void applyTemplateFromServer(
            SyncDao dao,
            String ownerUserId,
            String id,
            long serverVersion,
            long serverUpdatedAtMs,
            boolean deleted,
            @Nullable JSONObject payload) throws JSONException {
        WorkoutTemplateEntity existing = dao.findTemplateAny(id, ownerUserId);
        if (deleted) {
            if (existing != null) {
                existing.deletedAt = existing.deletedAt == null ? serverUpdatedAtMs : existing.deletedAt;
                existing.updatedAt = serverUpdatedAtMs;
                existing.syncStatus = SyncStatus.SYNCED;
                existing.serverVersion = serverVersion;
                dao.updateTemplate(existing);
            }
            return;
        }
        if (payload == null) {
            return;
        }
        WorkoutTemplateEntity entity = existing == null ? new WorkoutTemplateEntity() : existing;
        entity.id = id;
        entity.ownerUserId = ownerUserId;
        entity.name = payload.getString("name");
        entity.description = optNullableString(payload, "description");
        entity.notes = optNullableString(payload, "notes");
        entity.sortOrder = payload.optInt("sortOrder", 0);
        entity.archivedAt = optNullableLong(payload, "archivedAt");
        entity.origin = parseEnum(payload, "origin", TemplateOrigin.class, TemplateOrigin.CREATED);
        entity.originTemplateId = optNullableString(payload, "originTemplateId");
        entity.createdAt = payload.optLong("createdAt", serverUpdatedAtMs);
        entity.updatedAt = payload.optLong("updatedAt", serverUpdatedAtMs);
        entity.deletedAt = optNullableLong(payload, "deletedAt");
        entity.syncStatus = SyncStatus.SYNCED;
        entity.serverVersion = serverVersion;

        if (existing == null) {
            dao.insertTemplate(entity);
        } else {
            dao.updateTemplate(entity);
            dao.deleteTemplateExercises(id);
            dao.deleteTemplateGroups(id);
        }

        JSONArray groupsArr = payload.optJSONArray("groups");
        if (groupsArr != null && groupsArr.length() > 0) {
            List<TemplateExerciseGroupEntity> groups = new ArrayList<>(groupsArr.length());
            for (int i = 0; i < groupsArr.length(); i++) {
                JSONObject o = groupsArr.getJSONObject(i);
                TemplateExerciseGroupEntity g = new TemplateExerciseGroupEntity();
                g.id = o.getString("id");
                g.templateId = id;
                g.label = o.getString("label");
                g.techniqueId = optNullableString(o, "techniqueId");
                g.restAfterRoundSeconds = o.optInt("restAfterRoundSeconds", 0);
                g.position = o.optInt("position", i);
                groups.add(g);
            }
            dao.insertTemplateGroups(groups);
        }

        JSONArray exArr = payload.optJSONArray("exercises");
        Set<String> insertedExerciseIds = new HashSet<>();
        if (exArr != null && exArr.length() > 0) {
            List<TemplateExerciseEntity> exercises = new ArrayList<>(exArr.length());
            for (int i = 0; i < exArr.length(); i++) {
                JSONObject o = exArr.getJSONObject(i);
                String exerciseId = o.getString("exerciseId");
                if (!dao.exerciseVisibleToUser(exerciseId, ownerUserId)) {
                    continue;
                }
                TemplateExerciseEntity e = new TemplateExerciseEntity();
                e.id = o.getString("id");
                e.templateId = id;
                e.exerciseId = exerciseId;
                e.groupId = optNullableString(o, "groupId");
                e.position = o.optInt("position", i);
                e.restSeconds = o.optInt("restSeconds", 0);
                e.notes = optNullableString(o, "notes");
                e.sideMode = parseEnum(o, "sideMode", SideMode.class, SideMode.COMBINED);
                e.techniqueId = optNullableString(o, "techniqueId");
                exercises.add(e);
                insertedExerciseIds.add(e.id);
            }
            if (!exercises.isEmpty()) {
                dao.insertTemplateExercises(exercises);
            }
        }

        JSONArray setsArr = payload.optJSONArray("sets");
        if (setsArr != null && setsArr.length() > 0 && !insertedExerciseIds.isEmpty()) {
            List<TemplateSetEntity> sets = new ArrayList<>(setsArr.length());
            for (int i = 0; i < setsArr.length(); i++) {
                JSONObject o = setsArr.getJSONObject(i);
                String templateExerciseId = o.getString("templateExerciseId");
                if (!insertedExerciseIds.contains(templateExerciseId)) {
                    continue;
                }
                TemplateSetEntity s = new TemplateSetEntity();
                s.id = o.getString("id");
                s.templateExerciseId = templateExerciseId;
                s.position = o.optInt("position", i);
                s.targetRepsMin = optNullableInt(o, "targetRepsMin");
                s.targetRepsMax = optNullableInt(o, "targetRepsMax");
                s.targetWeightGrams = optNullableLong(o, "targetWeightGrams");
                s.targetDurationSeconds = optNullableInt(o, "targetDurationSeconds");
                s.restSeconds = optNullableInt(o, "restSeconds");
                s.techniqueId = optNullableString(o, "techniqueId");
                sets.add(s);
            }
            if (!sets.isEmpty()) {
                dao.insertTemplateSets(sets);
            }
        }
    }

    public static String cloneTemplateConflictCopy(
            SyncDao dao,
            WorkoutTemplateEntity local,
            @Nullable String deviceLabel,
            long nowMs,
            IdGenerator ids) {
        String newTemplateId = ids.newId();
        WorkoutTemplateEntity copy = new WorkoutTemplateEntity();
        copy.id = newTemplateId;
        copy.ownerUserId = local.ownerUserId;
        copy.name = SyncConflictRules.conflictCopyName(local.name, deviceLabel);
        copy.description = local.description;
        copy.notes = local.notes;
        copy.sortOrder = local.sortOrder + 1;
        copy.archivedAt = local.archivedAt;
        copy.origin = TemplateOrigin.DUPLICATED;
        copy.originTemplateId = local.id;
        copy.createdAt = nowMs;
        copy.updatedAt = nowMs;
        copy.deletedAt = null;
        copy.syncStatus = SyncStatus.PENDING;
        copy.serverVersion = null;
        dao.insertTemplate(copy);

        Map<String, String> groupMap = new HashMap<>();
        List<TemplateExerciseGroupEntity> origGroups = dao.findTemplateGroups(local.id);
        if (!origGroups.isEmpty()) {
            List<TemplateExerciseGroupEntity> newGroups = new ArrayList<>(origGroups.size());
            for (TemplateExerciseGroupEntity g : origGroups) {
                String newGroupId = ids.newId();
                groupMap.put(g.id, newGroupId);
                TemplateExerciseGroupEntity ng = new TemplateExerciseGroupEntity();
                ng.id = newGroupId;
                ng.templateId = newTemplateId;
                ng.label = g.label;
                ng.techniqueId = g.techniqueId;
                ng.restAfterRoundSeconds = g.restAfterRoundSeconds;
                ng.position = g.position;
                newGroups.add(ng);
            }
            dao.insertTemplateGroups(newGroups);
        }

        Map<String, String> exMap = new HashMap<>();
        List<TemplateExerciseEntity> origExercises = dao.findTemplateExercises(local.id);
        if (!origExercises.isEmpty()) {
            List<TemplateExerciseEntity> newExercises = new ArrayList<>(origExercises.size());
            for (TemplateExerciseEntity e : origExercises) {
                String newExId = ids.newId();
                exMap.put(e.id, newExId);
                TemplateExerciseEntity ne = new TemplateExerciseEntity();
                ne.id = newExId;
                ne.templateId = newTemplateId;
                ne.exerciseId = e.exerciseId;
                ne.groupId = e.groupId == null ? null : groupMap.get(e.groupId);
                ne.position = e.position;
                ne.restSeconds = e.restSeconds;
                ne.notes = e.notes;
                ne.sideMode = e.sideMode;
                ne.techniqueId = e.techniqueId;
                newExercises.add(ne);
            }
            dao.insertTemplateExercises(newExercises);
        }

        List<TemplateSetEntity> origSets = dao.findTemplateSets(local.id);
        if (!origSets.isEmpty()) {
            List<TemplateSetEntity> newSets = new ArrayList<>(origSets.size());
            for (TemplateSetEntity s : origSets) {
                String mappedEx = exMap.get(s.templateExerciseId);
                if (mappedEx == null) {
                    continue;
                }
                TemplateSetEntity ns = new TemplateSetEntity();
                ns.id = ids.newId();
                ns.templateExerciseId = mappedEx;
                ns.position = s.position;
                ns.targetRepsMin = s.targetRepsMin;
                ns.targetRepsMax = s.targetRepsMax;
                ns.targetWeightGrams = s.targetWeightGrams;
                ns.targetDurationSeconds = s.targetDurationSeconds;
                ns.restSeconds = s.restSeconds;
                ns.techniqueId = s.techniqueId;
                newSets.add(ns);
            }
            dao.insertTemplateSets(newSets);
        }
        return copy.name;
    }

    // ------------------------------------------------------------------ WorkoutSession

    public static JSONObject encodeSession(SyncDao dao, WorkoutSessionEntity root) throws JSONException {
        JSONObject json = new JSONObject();
        json.put("id", root.id);
        putNullableString(json, "templateId", root.templateId);
        putNullableString(json, "routineId", root.routineId);
        putNullableString(json, "routineDate", root.routineDate);
        json.put("name", root.name);
        putNullableString(json, "notes", root.notes);
        json.put("status", root.status.name());
        json.put("startedAt", root.startedAt);
        putNullableLong(json, "endedAt", root.endedAt);
        json.put("timeZone", root.timeZone);
        json.put("localDate", root.localDate);
        json.put("totalPausedMs", root.totalPausedMs);
        putNullableInt(json, "rating", root.rating);
        json.put("createdAt", root.createdAt);
        json.put("updatedAt", root.updatedAt);
        putNullableLong(json, "deletedAt", root.deletedAt);

        JSONArray pauses = new JSONArray();
        for (SessionPauseEntity p : dao.findSessionPauses(root.id)) {
            JSONObject obj = new JSONObject();
            obj.put("id", p.id);
            obj.put("startedAt", p.startedAt);
            putNullableLong(obj, "endedAt", p.endedAt);
            pauses.put(obj);
        }
        json.put("pauses", pauses);

        JSONArray groups = new JSONArray();
        for (SessionExerciseGroupEntity g : dao.findSessionGroups(root.id)) {
            JSONObject obj = new JSONObject();
            obj.put("id", g.id);
            obj.put("label", g.label);
            putNullableString(obj, "techniqueId", g.techniqueId);
            putNullableString(obj, "techniqueCode", g.techniqueCode);
            obj.put("restAfterRoundSeconds", g.restAfterRoundSeconds);
            obj.put("position", g.position);
            groups.put(obj);
        }
        json.put("groups", groups);

        JSONArray exercises = new JSONArray();
        for (SessionExerciseEntity e : dao.findSessionExercises(root.id)) {
            JSONObject obj = new JSONObject();
            obj.put("id", e.id);
            putNullableString(obj, "groupId", e.groupId);
            obj.put("exerciseId", e.exerciseId);
            putNullableString(obj, "templateExerciseId", e.templateExerciseId);
            obj.put("position", e.position);
            obj.put("exerciseName", e.exerciseName);
            obj.put("trackingType", e.trackingType.name());
            obj.put("loadBasis", e.loadBasis.name());
            obj.put("implementCount", e.implementCount);
            obj.put("laterality", e.laterality.name());
            obj.put("sideMode", e.sideMode.name());
            obj.put("restSeconds", e.restSeconds);
            putNullableString(obj, "permanentNotes", e.permanentNotes);
            putNullableString(obj, "notes", e.notes);
            putNullableString(obj, "previousSessionExerciseId", e.previousSessionExerciseId);
            putNullableLong(obj, "startedAt", e.startedAt);
            putNullableString(obj, "techniqueId", e.techniqueId);
            exercises.put(obj);
        }
        json.put("exercises", exercises);

        JSONArray sets = new JSONArray();
        for (SetLogEntity s : dao.findSessionSets(root.id)) {
            JSONObject obj = new JSONObject();
            obj.put("id", s.id);
            obj.put("sessionExerciseId", s.sessionExerciseId);
            putNullableString(obj, "parentSetId", s.parentSetId);
            obj.put("position", s.position);
            putNullableString(obj, "techniqueId", s.techniqueId);
            putNullableInt(obj, "plannedRepsMin", s.plannedRepsMin);
            putNullableInt(obj, "plannedRepsMax", s.plannedRepsMax);
            putNullableLong(obj, "plannedWeightGrams", s.plannedWeightGrams);
            putNullableInt(obj, "plannedDurationSeconds", s.plannedDurationSeconds);
            obj.put("plannedRestSeconds", s.plannedRestSeconds);
            putNullableLong(obj, "weightGrams", s.weightGrams);
            putNullableInt(obj, "reps", s.reps);
            putNullableInt(obj, "repsLeft", s.repsLeft);
            putNullableInt(obj, "repsRight", s.repsRight);
            putNullableInt(obj, "durationSeconds", s.durationSeconds);
            obj.put("status", s.status.name());
            putNullableLong(obj, "completedAt", s.completedAt);
            putNullableString(obj, "notes", s.notes);
            sets.put(obj);
        }
        json.put("sets", sets);
        return json;
    }

    public static void applySessionFromServer(
            SyncDao dao,
            String ownerUserId,
            String id,
            long serverVersion,
            long serverUpdatedAtMs,
            boolean deleted,
            @Nullable JSONObject payload) throws JSONException {
        WorkoutSessionEntity existing = dao.findSessionAny(id, ownerUserId);
        if (deleted) {
            if (existing != null) {
                existing.deletedAt = existing.deletedAt == null ? serverUpdatedAtMs : existing.deletedAt;
                existing.updatedAt = serverUpdatedAtMs;
                existing.syncStatus = SyncStatus.SYNCED;
                existing.serverVersion = serverVersion;
                dao.updateSession(existing);
            }
            return;
        }
        if (payload == null) {
            return;
        }
        SessionStatus incomingStatus = parseEnum(
                payload, "status", SessionStatus.class, SessionStatus.COMPLETED);
        if (incomingStatus == SessionStatus.ACTIVE) {
            // Active sessions never sync across devices (docs/SYNC.md §1).
            return;
        }

        WorkoutSessionEntity entity = existing == null ? new WorkoutSessionEntity() : existing;
        entity.id = id;
        entity.ownerUserId = ownerUserId;
        entity.templateId = optNullableString(payload, "templateId");
        entity.routineId = optNullableString(payload, "routineId");
        entity.routineDate = optNullableString(payload, "routineDate");
        entity.name = payload.getString("name");
        entity.notes = optNullableString(payload, "notes");
        entity.status = incomingStatus;
        entity.startedAt = payload.getLong("startedAt");
        entity.endedAt = optNullableLong(payload, "endedAt");
        entity.timeZone = payload.optString("timeZone", "UTC");
        entity.localDate = payload.getString("localDate");
        entity.totalPausedMs = payload.optLong("totalPausedMs", 0L);
        entity.rating = optNullableInt(payload, "rating");
        entity.restSetLogId = null;
        entity.restEndsAt = null;
        entity.restRemainingMsWhenPaused = null;
        entity.createdAt = payload.optLong("createdAt", serverUpdatedAtMs);
        entity.updatedAt = payload.optLong("updatedAt", serverUpdatedAtMs);
        entity.deletedAt = optNullableLong(payload, "deletedAt");
        entity.syncStatus = SyncStatus.SYNCED;
        entity.serverVersion = serverVersion;

        if (existing == null) {
            dao.insertSession(entity);
        } else {
            dao.updateSession(entity);
            dao.deleteSessionPauses(id);
            dao.deleteSessionExercises(id);
            dao.deleteSessionGroups(id);
        }

        JSONArray pausesArr = payload.optJSONArray("pauses");
        if (pausesArr != null && pausesArr.length() > 0) {
            List<SessionPauseEntity> pauses = new ArrayList<>(pausesArr.length());
            for (int i = 0; i < pausesArr.length(); i++) {
                JSONObject o = pausesArr.getJSONObject(i);
                SessionPauseEntity p = new SessionPauseEntity();
                p.id = o.getString("id");
                p.sessionId = id;
                p.startedAt = o.getLong("startedAt");
                p.endedAt = optNullableLong(o, "endedAt");
                pauses.add(p);
            }
            dao.insertSessionPauses(pauses);
        }

        JSONArray groupsArr = payload.optJSONArray("groups");
        if (groupsArr != null && groupsArr.length() > 0) {
            List<SessionExerciseGroupEntity> groups = new ArrayList<>(groupsArr.length());
            for (int i = 0; i < groupsArr.length(); i++) {
                JSONObject o = groupsArr.getJSONObject(i);
                SessionExerciseGroupEntity g = new SessionExerciseGroupEntity();
                g.id = o.getString("id");
                g.sessionId = id;
                g.label = o.getString("label");
                g.techniqueId = optNullableString(o, "techniqueId");
                g.techniqueCode = optNullableString(o, "techniqueCode");
                g.restAfterRoundSeconds = o.optInt("restAfterRoundSeconds", 0);
                g.position = o.optInt("position", i);
                groups.add(g);
            }
            dao.insertSessionGroups(groups);
        }

        JSONArray exArr = payload.optJSONArray("exercises");
        Set<String> insertedExerciseIds = new HashSet<>();
        if (exArr != null && exArr.length() > 0) {
            List<SessionExerciseEntity> exercises = new ArrayList<>(exArr.length());
            for (int i = 0; i < exArr.length(); i++) {
                JSONObject o = exArr.getJSONObject(i);
                String exerciseId = o.getString("exerciseId");
                if (!dao.exerciseVisibleToUser(exerciseId, ownerUserId)) {
                    continue;
                }
                SessionExerciseEntity e = new SessionExerciseEntity();
                e.id = o.getString("id");
                e.sessionId = id;
                e.groupId = optNullableString(o, "groupId");
                e.exerciseId = exerciseId;
                e.templateExerciseId = optNullableString(o, "templateExerciseId");
                e.position = o.optInt("position", i);
                e.exerciseName = o.getString("exerciseName");
                e.trackingType = parseEnum(o, "trackingType", TrackingType.class, TrackingType.WEIGHT_REPS);
                e.loadBasis = parseEnum(o, "loadBasis", LoadBasis.class, LoadBasis.TOTAL);
                e.implementCount = o.optInt("implementCount", 1);
                e.laterality = parseEnum(o, "laterality", Laterality.class, Laterality.BILATERAL);
                e.sideMode = parseEnum(o, "sideMode", SideMode.class, SideMode.COMBINED);
                e.restSeconds = o.optInt("restSeconds", 0);
                e.permanentNotes = optNullableString(o, "permanentNotes");
                e.notes = optNullableString(o, "notes");
                e.previousSessionExerciseId = optNullableString(o, "previousSessionExerciseId");
                e.startedAt = optNullableLong(o, "startedAt");
                e.techniqueId = optNullableString(o, "techniqueId");
                exercises.add(e);
                insertedExerciseIds.add(e.id);
            }
            if (!exercises.isEmpty()) {
                dao.insertSessionExercises(exercises);
            }
        }

        JSONArray setsArr = payload.optJSONArray("sets");
        if (setsArr != null && setsArr.length() > 0 && !insertedExerciseIds.isEmpty()) {
            List<SetLogEntity> parentSets = new ArrayList<>();
            List<SetLogEntity> childSets = new ArrayList<>();
            Set<String> insertedParentIds = new HashSet<>();
            for (int i = 0; i < setsArr.length(); i++) {
                JSONObject o = setsArr.getJSONObject(i);
                String sessionExerciseId = o.getString("sessionExerciseId");
                if (!insertedExerciseIds.contains(sessionExerciseId)) {
                    continue;
                }
                SetLogEntity s = new SetLogEntity();
                s.id = o.getString("id");
                s.sessionExerciseId = sessionExerciseId;
                s.parentSetId = optNullableString(o, "parentSetId");
                s.position = o.optInt("position", i);
                s.techniqueId = optNullableString(o, "techniqueId");
                s.plannedRepsMin = optNullableInt(o, "plannedRepsMin");
                s.plannedRepsMax = optNullableInt(o, "plannedRepsMax");
                s.plannedWeightGrams = optNullableLong(o, "plannedWeightGrams");
                s.plannedDurationSeconds = optNullableInt(o, "plannedDurationSeconds");
                s.plannedRestSeconds = o.optInt("plannedRestSeconds", 0);
                s.weightGrams = optNullableLong(o, "weightGrams");
                s.reps = optNullableInt(o, "reps");
                s.repsLeft = optNullableInt(o, "repsLeft");
                s.repsRight = optNullableInt(o, "repsRight");
                s.durationSeconds = optNullableInt(o, "durationSeconds");
                s.status = parseEnum(o, "status", SetStatus.class, SetStatus.COMPLETED);
                s.completedAt = optNullableLong(o, "completedAt");
                s.notes = optNullableString(o, "notes");
                if (s.parentSetId == null) {
                    parentSets.add(s);
                    insertedParentIds.add(s.id);
                } else {
                    childSets.add(s);
                }
            }
            if (!parentSets.isEmpty()) {
                dao.insertSetLogs(parentSets);
            }
            if (!childSets.isEmpty()) {
                List<SetLogEntity> validChildSets = new ArrayList<>(childSets.size());
                for (SetLogEntity child : childSets) {
                    if (insertedParentIds.contains(child.parentSetId)) {
                        validChildSets.add(child);
                    }
                }
                if (!validChildSets.isEmpty()) {
                    dao.insertSetLogs(validChildSets);
                }
            }
        }
    }

    // ------------------------------------------------------------------ Custom Exercise

    public static JSONObject encodeCustomExercise(SyncDao dao, ExerciseEntity root) throws JSONException {
        JSONObject json = new JSONObject();
        json.put("id", root.id);
        json.put("name", root.name);
        putNullableString(json, "aliases", root.aliases);
        json.put("searchText", root.searchText);
        putNullableString(json, "description", root.description);
        putNullableString(json, "instructions", root.instructions);
        putNullableString(json, "tips", root.tips);
        putNullableString(json, "commonMistakes", root.commonMistakes);
        putNullableString(json, "notes", root.notes);
        json.put("trackingType", root.trackingType.name());
        json.put("loadBasis", root.loadBasis.name());
        json.put("implementCount", root.implementCount);
        json.put("laterality", root.laterality.name());
        json.put("isActive", root.isActive);
        json.put("createdAt", root.createdAt);
        json.put("updatedAt", root.updatedAt);
        putNullableLong(json, "deletedAt", root.deletedAt);

        JSONArray muscles = new JSONArray();
        for (ExerciseMuscleEntity m : dao.findExerciseMuscles(root.id)) {
            JSONObject obj = new JSONObject();
            obj.put("muscleId", m.muscleId);
            obj.put("role", m.role.name());
            obj.put("sortOrder", m.sortOrder);
            muscles.put(obj);
        }
        json.put("muscles", muscles);

        JSONArray equipment = new JSONArray();
        for (ExerciseEquipmentEntity eq : dao.findExerciseEquipment(root.id)) {
            JSONObject obj = new JSONObject();
            obj.put("equipmentId", eq.equipmentId);
            obj.put("isPrimary", eq.isPrimary);
            equipment.put(obj);
        }
        json.put("equipment", equipment);
        return json;
    }

    public static void applyCustomExerciseFromServer(
            SyncDao dao,
            String ownerUserId,
            String id,
            long serverVersion,
            long serverUpdatedAtMs,
            boolean deleted,
            @Nullable JSONObject payload) throws JSONException {
        ExerciseEntity existing = dao.findExerciseAny(id);
        if (existing != null && !ownerUserId.equals(existing.ownerUserId)) {
            // Never overwrite a system catalog exercise or another account's exercise (docs/SYNC.md §8).
            return;
        }
        if (deleted) {
            if (existing != null && ownerUserId.equals(existing.ownerUserId)) {
                existing.isActive = false;
                existing.deletedAt = existing.deletedAt == null ? serverUpdatedAtMs : existing.deletedAt;
                existing.updatedAt = serverUpdatedAtMs;
                existing.syncStatus = SyncStatus.SYNCED;
                existing.serverVersion = serverVersion;
                dao.updateExercise(existing);
            }
            return;
        }
        if (payload == null) {
            return;
        }
        ExerciseEntity entity = existing == null ? new ExerciseEntity() : existing;
        entity.id = id;
        entity.ownerUserId = ownerUserId;
        entity.code = null;
        entity.name = payload.getString("name");
        entity.aliases = optNullableString(payload, "aliases");
        entity.searchText = payload.getString("searchText");
        entity.description = optNullableString(payload, "description");
        entity.instructions = optNullableString(payload, "instructions");
        entity.tips = optNullableString(payload, "tips");
        entity.commonMistakes = optNullableString(payload, "commonMistakes");
        entity.notes = optNullableString(payload, "notes");
        entity.trackingType = parseEnum(payload, "trackingType", TrackingType.class, TrackingType.WEIGHT_REPS);
        entity.loadBasis = parseEnum(payload, "loadBasis", LoadBasis.class, LoadBasis.TOTAL);
        entity.implementCount = payload.optInt("implementCount", 1);
        entity.laterality = parseEnum(payload, "laterality", Laterality.class, Laterality.BILATERAL);
        entity.isActive = payload.optBoolean("isActive", true);
        entity.createdAt = payload.optLong("createdAt", serverUpdatedAtMs);
        entity.updatedAt = payload.optLong("updatedAt", serverUpdatedAtMs);
        entity.deletedAt = optNullableLong(payload, "deletedAt");
        entity.syncStatus = SyncStatus.SYNCED;
        entity.serverVersion = serverVersion;

        if (existing == null) {
            dao.insertExercise(entity);
        } else {
            dao.updateExercise(entity);
            dao.deleteExerciseMuscles(id);
            dao.deleteExerciseEquipment(id);
        }

        JSONArray musclesArr = payload.optJSONArray("muscles");
        if (musclesArr != null && musclesArr.length() > 0) {
            List<ExerciseMuscleEntity> muscles = new ArrayList<>(musclesArr.length());
            for (int i = 0; i < musclesArr.length(); i++) {
                JSONObject o = musclesArr.getJSONObject(i);
                muscles.add(new ExerciseMuscleEntity(
                        id,
                        o.getString("muscleId"),
                        parseEnum(o, "role", MuscleRole.class, null),
                        o.optInt("sortOrder", i)));
            }
            dao.insertExerciseMuscles(muscles);
        }

        JSONArray eqArr = payload.optJSONArray("equipment");
        if (eqArr != null && eqArr.length() > 0) {
            List<ExerciseEquipmentEntity> eqs = new ArrayList<>(eqArr.length());
            for (int i = 0; i < eqArr.length(); i++) {
                JSONObject o = eqArr.getJSONObject(i);
                eqs.add(new ExerciseEquipmentEntity(
                        id,
                        o.getString("equipmentId"),
                        o.optBoolean("isPrimary", i == 0)));
            }
            dao.insertExerciseEquipment(eqs);
        }
    }

    public static String cloneCustomExerciseConflictCopy(
            SyncDao dao,
            ExerciseEntity local,
            @Nullable String deviceLabel,
            long nowMs,
            IdGenerator ids) {
        String newId = ids.newId();
        ExerciseEntity copy = new ExerciseEntity();
        copy.id = newId;
        copy.ownerUserId = local.ownerUserId;
        copy.code = null;
        copy.name = SyncConflictRules.conflictCopyName(local.name, deviceLabel);
        copy.aliases = local.aliases;
        copy.searchText = local.searchText;
        copy.description = local.description;
        copy.instructions = local.instructions;
        copy.tips = local.tips;
        copy.commonMistakes = local.commonMistakes;
        copy.notes = local.notes;
        copy.trackingType = local.trackingType;
        copy.loadBasis = local.loadBasis;
        copy.implementCount = local.implementCount;
        copy.laterality = local.laterality;
        copy.isActive = true;
        copy.createdAt = nowMs;
        copy.updatedAt = nowMs;
        copy.deletedAt = null;
        copy.syncStatus = SyncStatus.PENDING;
        copy.serverVersion = null;
        dao.insertExercise(copy);

        List<ExerciseMuscleEntity> origMuscles = dao.findExerciseMuscles(local.id);
        if (!origMuscles.isEmpty()) {
            List<ExerciseMuscleEntity> copiedMuscles = new ArrayList<>(origMuscles.size());
            for (ExerciseMuscleEntity m : origMuscles) {
                copiedMuscles.add(new ExerciseMuscleEntity(newId, m.muscleId, m.role, m.sortOrder));
            }
            dao.insertExerciseMuscles(copiedMuscles);
        }

        List<ExerciseEquipmentEntity> origEq = dao.findExerciseEquipment(local.id);
        if (!origEq.isEmpty()) {
            List<ExerciseEquipmentEntity> copiedEq = new ArrayList<>(origEq.size());
            for (ExerciseEquipmentEntity eq : origEq) {
                copiedEq.add(new ExerciseEquipmentEntity(newId, eq.equipmentId, eq.isPrimary));
            }
            dao.insertExerciseEquipment(copiedEq);
        }
        return copy.name;
    }

    // ------------------------------------------------------------------ Routine

    public static JSONObject encodeRoutine(SyncDao dao, RoutineEntity root) throws JSONException {
        JSONObject json = new JSONObject();
        json.put("id", root.id);
        json.put("name", root.name);
        json.put("kind", root.kind.name());
        json.put("anchorDate", root.anchorDate);
        json.put("isActive", root.isActive);
        json.put("reminderEnabled", root.reminderEnabled);
        json.put("reminderTime", root.reminderTime);
        json.put("reminderLeadMinutes", root.reminderLeadMinutes);
        json.put("createdAt", root.createdAt);
        json.put("updatedAt", root.updatedAt);
        putNullableLong(json, "deletedAt", root.deletedAt);

        JSONArray slots = new JSONArray();
        for (RoutineSlotEntity s : dao.findRoutineSlots(root.id)) {
            JSONObject obj = new JSONObject();
            obj.put("id", s.id);
            obj.put("dayIndex", s.dayIndex);
            putNullableString(obj, "templateId", s.templateId);
            putNullableString(obj, "label", s.label);
            slots.put(obj);
        }
        json.put("slots", slots);
        return json;
    }

    public static void applyRoutineFromServer(
            SyncDao dao,
            String ownerUserId,
            String id,
            long serverVersion,
            long serverUpdatedAtMs,
            boolean deleted,
            @Nullable JSONObject payload) throws JSONException {
        RoutineEntity existing = dao.findRoutineAny(id, ownerUserId);
        if (deleted) {
            if (existing != null) {
                existing.isActive = false;
                existing.deletedAt = existing.deletedAt == null ? serverUpdatedAtMs : existing.deletedAt;
                existing.updatedAt = serverUpdatedAtMs;
                existing.syncStatus = SyncStatus.SYNCED;
                existing.serverVersion = serverVersion;
                dao.updateRoutine(existing);
            }
            return;
        }
        if (payload == null) {
            return;
        }
        RoutineEntity entity = existing == null ? new RoutineEntity() : existing;
        entity.id = id;
        entity.ownerUserId = ownerUserId;
        entity.name = payload.getString("name");
        entity.kind = parseEnum(payload, "kind", RoutineKind.class, null);
        entity.anchorDate = payload.getString("anchorDate");
        entity.isActive = payload.optBoolean("isActive", false);
        entity.reminderEnabled = payload.optBoolean("reminderEnabled", false);
        entity.reminderTime = payload.optString("reminderTime", "07:00");
        entity.reminderLeadMinutes = payload.optInt("reminderLeadMinutes", 0);
        entity.createdAt = payload.optLong("createdAt", serverUpdatedAtMs);
        entity.updatedAt = payload.optLong("updatedAt", serverUpdatedAtMs);
        entity.deletedAt = optNullableLong(payload, "deletedAt");
        entity.syncStatus = SyncStatus.SYNCED;
        entity.serverVersion = serverVersion;

        if (existing == null) {
            dao.insertRoutine(entity);
        } else {
            dao.updateRoutine(entity);
            dao.deleteRoutineSlots(id);
        }

        JSONArray slotsArr = payload.optJSONArray("slots");
        if (slotsArr != null && slotsArr.length() > 0) {
            List<RoutineSlotEntity> slots = new ArrayList<>(slotsArr.length());
            Set<Integer> seenDayIndexes = new HashSet<>();
            for (int i = 0; i < slotsArr.length(); i++) {
                JSONObject o = slotsArr.getJSONObject(i);
                int dayIndex = o.getInt("dayIndex");
                if (!seenDayIndexes.add(dayIndex)) {
                    continue;
                }
                RoutineSlotEntity s = new RoutineSlotEntity();
                s.id = o.getString("id");
                s.routineId = id;
                s.dayIndex = dayIndex;
                s.templateId = optNullableString(o, "templateId");
                s.label = optNullableString(o, "label");
                slots.add(s);
            }
            if (!slots.isEmpty()) {
                dao.insertRoutineSlots(slots);
            }
        }
    }

    public static String cloneRoutineConflictCopy(
            SyncDao dao,
            RoutineEntity local,
            @Nullable String deviceLabel,
            long nowMs,
            IdGenerator ids) {
        String newId = ids.newId();
        RoutineEntity copy = new RoutineEntity();
        copy.id = newId;
        copy.ownerUserId = local.ownerUserId;
        copy.name = SyncConflictRules.conflictCopyName(local.name, deviceLabel);
        copy.kind = local.kind;
        copy.anchorDate = local.anchorDate;
        copy.isActive = false; // Do not override active exclusivity on conflict copy
        copy.reminderEnabled = local.reminderEnabled;
        copy.reminderTime = local.reminderTime;
        copy.reminderLeadMinutes = local.reminderLeadMinutes;
        copy.createdAt = nowMs;
        copy.updatedAt = nowMs;
        copy.deletedAt = null;
        copy.syncStatus = SyncStatus.PENDING;
        copy.serverVersion = null;
        dao.insertRoutine(copy);

        List<RoutineSlotEntity> origSlots = dao.findRoutineSlots(local.id);
        if (!origSlots.isEmpty()) {
            List<RoutineSlotEntity> copiedSlots = new ArrayList<>(origSlots.size());
            for (RoutineSlotEntity s : origSlots) {
                RoutineSlotEntity ns = new RoutineSlotEntity();
                ns.id = ids.newId();
                ns.routineId = newId;
                ns.dayIndex = s.dayIndex;
                ns.templateId = s.templateId;
                ns.label = s.label;
                copiedSlots.add(ns);
            }
            dao.insertRoutineSlots(copiedSlots);
        }
        return copy.name;
    }

    // ------------------------------------------------------------------ BodyMeasurement

    public static JSONObject encodeBodyMeasurement(SyncDao dao, BodyMeasurementEntity root) throws JSONException {
        JSONObject json = new JSONObject();
        json.put("id", root.id);
        json.put("measuredAt", root.measuredAt);
        json.put("localDate", root.localDate);
        json.put("source", root.source);
        putNullableString(json, "deviceName", root.deviceName);
        putNullableString(json, "notes", root.notes);
        json.put("createdAt", root.createdAt);
        json.put("updatedAt", root.updatedAt);
        putNullableLong(json, "deletedAt", root.deletedAt);

        JSONArray values = new JSONArray();
        for (BodyMetricValueEntity v : dao.findBodyMetricValues(root.id)) {
            JSONObject obj = new JSONObject();
            obj.put("id", v.id);
            obj.put("metricId", v.metricId);
            obj.put("value", v.value);
            values.put(obj);
        }
        json.put("values", values);
        return json;
    }

    public static void applyBodyMeasurementFromServer(
            SyncDao dao,
            String ownerUserId,
            String id,
            long serverVersion,
            long serverUpdatedAtMs,
            boolean deleted,
            @Nullable JSONObject payload) throws JSONException {
        BodyMeasurementEntity existing = dao.findBodyMeasurementAny(id, ownerUserId);
        if (deleted) {
            if (existing != null) {
                existing.deletedAt = existing.deletedAt == null ? serverUpdatedAtMs : existing.deletedAt;
                existing.updatedAt = serverUpdatedAtMs;
                existing.syncStatus = SyncStatus.SYNCED;
                existing.serverVersion = serverVersion;
                dao.updateBodyMeasurement(existing);
            }
            return;
        }
        if (payload == null) {
            return;
        }
        BodyMeasurementEntity entity = existing == null ? new BodyMeasurementEntity() : existing;
        entity.id = id;
        entity.ownerUserId = ownerUserId;
        entity.measuredAt = payload.getLong("measuredAt");
        entity.localDate = payload.getString("localDate");
        entity.source = payload.optString("source", "MANUAL");
        entity.deviceName = optNullableString(payload, "deviceName");
        entity.notes = optNullableString(payload, "notes");
        entity.createdAt = payload.optLong("createdAt", serverUpdatedAtMs);
        entity.updatedAt = payload.optLong("updatedAt", serverUpdatedAtMs);
        entity.deletedAt = optNullableLong(payload, "deletedAt");
        entity.syncStatus = SyncStatus.SYNCED;
        entity.serverVersion = serverVersion;

        if (existing == null) {
            dao.insertBodyMeasurement(entity);
        } else {
            dao.updateBodyMeasurement(entity);
            dao.deleteBodyMetricValues(id);
        }

        JSONArray valuesArr = payload.optJSONArray("values");
        if (valuesArr != null && valuesArr.length() > 0) {
            for (BodyMetricDefinitionEntity def : BodyMetricDefinitionEntity.allBundled()) {
                dao.insertBodyMetricDefinitionIfAbsent(def);
            }
            List<BodyMetricValueEntity> values = new ArrayList<>(valuesArr.length());
            Set<String> seenMetricIds = new HashSet<>();
            for (int i = 0; i < valuesArr.length(); i++) {
                JSONObject o = valuesArr.getJSONObject(i);
                String metricId = o.getString("metricId");
                if (!seenMetricIds.add(metricId) || !dao.bodyMetricDefinitionExists(metricId)) {
                    continue;
                }
                BodyMetricValueEntity v = new BodyMetricValueEntity();
                v.id = o.getString("id");
                v.measurementId = id;
                v.metricId = metricId;
                v.value = o.getDouble("value");
                values.add(v);
            }
            if (!values.isEmpty()) {
                dao.insertBodyMetricValues(values);
            }
        }
    }

    // ------------------------------------------------------------------ Goal

    public static JSONObject encodeGoal(GoalEntity root) throws JSONException {
        JSONObject json = new JSONObject();
        json.put("id", root.id);
        json.put("kind", root.kind.name());
        json.put("target", root.target);
        json.put("startsOn", root.startsOn);
        putNullableString(json, "endsOn", root.endsOn);
        json.put("isActive", root.isActive);
        json.put("createdAt", root.createdAt);
        json.put("updatedAt", root.updatedAt);
        putNullableLong(json, "deletedAt", root.deletedAt);
        return json;
    }

    public static void applyGoalFromServer(
            SyncDao dao,
            String ownerUserId,
            String id,
            long serverVersion,
            long serverUpdatedAtMs,
            boolean deleted,
            @Nullable JSONObject payload) throws JSONException {
        GoalEntity existing = dao.findGoalAny(id, ownerUserId);
        if (deleted) {
            if (existing != null) {
                existing.isActive = false;
                existing.deletedAt = existing.deletedAt == null ? serverUpdatedAtMs : existing.deletedAt;
                existing.updatedAt = serverUpdatedAtMs;
                existing.syncStatus = SyncStatus.SYNCED;
                existing.serverVersion = serverVersion;
                dao.updateGoal(existing);
            }
            return;
        }
        if (payload == null) {
            return;
        }
        GoalEntity entity = existing == null ? new GoalEntity() : existing;
        entity.id = id;
        entity.ownerUserId = ownerUserId;
        entity.kind = parseEnum(payload, "kind", GoalKind.class, null);
        entity.target = payload.getInt("target");
        entity.startsOn = payload.getString("startsOn");
        entity.endsOn = optNullableString(payload, "endsOn");
        entity.isActive = payload.optBoolean("isActive", false);
        entity.createdAt = payload.optLong("createdAt", serverUpdatedAtMs);
        entity.updatedAt = payload.optLong("updatedAt", serverUpdatedAtMs);
        entity.deletedAt = optNullableLong(payload, "deletedAt");
        entity.syncStatus = SyncStatus.SYNCED;
        entity.serverVersion = serverVersion;

        if (existing == null) {
            dao.insertGoal(entity);
        } else {
            dao.updateGoal(entity);
        }
    }

    // ------------------------------------------------------------------ UserSetting

    public static JSONObject encodeUserSetting(UserSettingEntity setting) throws JSONException {
        JSONObject json = new JSONObject();
        json.put("key", setting.key);
        json.put("value", setting.value);
        json.put("updatedAt", setting.updatedAt);
        return json;
    }

    public static void applyUserSettingFromServer(
            SyncDao dao,
            String ownerUserId,
            String settingKey,
            long serverUpdatedAtMs,
            boolean deleted,
            @Nullable JSONObject payload) throws JSONException {
        if (deleted) {
            dao.hardDeleteUserSetting(ownerUserId, settingKey);
            return;
        }
        if (payload == null) {
            return;
        }
        UserSettingEntity entity = new UserSettingEntity();
        entity.ownerUserId = ownerUserId;
        entity.key = payload.optString("key", settingKey);
        entity.value = payload.getString("value");
        entity.updatedAt = serverUpdatedAtMs;
        entity.syncStatus = SyncStatus.SYNCED;
        dao.upsertUserSetting(entity);
    }

    // ------------------------------------------------------------------ Append-only events

    public static JSONObject encodeRoutineAdjustment(RoutineAdjustmentEntity event) throws JSONException {
        JSONObject json = new JSONObject();
        json.put("id", event.id);
        json.put("routineId", event.routineId);
        json.put("kind", event.kind.name());
        json.put("effectiveDate", event.effectiveDate);
        json.put("days", event.days);
        putNullableString(json, "templateId", event.templateId);
        putNullableString(json, "sessionId", event.sessionId);
        json.put("createdAt", event.createdAt);
        return json;
    }

    public static void applyRoutineAdjustmentFromServer(
            SyncDao dao,
            String ownerUserId,
            String id,
            @Nullable JSONObject payload) throws JSONException {
        if (payload == null || dao.findRoutineAdjustmentById(id) != null) {
            return;
        }
        String routineId = payload.getString("routineId");
        if (dao.findRoutineAny(routineId, ownerUserId) == null) {
            return;
        }
        RoutineAdjustmentEntity entity = new RoutineAdjustmentEntity();
        entity.id = id;
        entity.routineId = routineId;
        entity.kind = parseEnum(payload, "kind", RoutineAdjustment.Kind.class, null);
        entity.effectiveDate = payload.getString("effectiveDate");
        entity.days = payload.optInt("days", 0);
        String templateId = optNullableString(payload, "templateId");
        entity.templateId = (templateId != null && dao.templateOwnedBy(templateId, ownerUserId))
                ? templateId : null;
        String sessionId = optNullableString(payload, "sessionId");
        entity.sessionId = (sessionId != null && dao.sessionOwnedBy(sessionId, ownerUserId))
                ? sessionId : null;
        entity.createdAt = payload.getLong("createdAt");
        entity.syncStatus = SyncStatus.SYNCED;
        dao.insertRoutineAdjustmentIfAbsent(entity);
    }

    public static JSONObject encodePersonalRecord(PersonalRecordEntity pr) throws JSONException {
        JSONObject json = new JSONObject();
        json.put("id", pr.id);
        json.put("exerciseId", pr.exerciseId);
        json.put("recordType", pr.recordType.name());
        json.put("value", pr.value);
        putNullableLong(json, "weightGrams", pr.weightGrams);
        putNullableInt(json, "reps", pr.reps);
        json.put("loadBasis", pr.loadBasis.name());
        json.put("sessionId", pr.sessionId);
        putNullableString(json, "setLogId", pr.setLogId);
        json.put("achievedAt", pr.achievedAt);
        json.put("isBaseline", pr.isBaseline);
        return json;
    }

    public static void applyPersonalRecordFromServer(
            SyncDao dao,
            String ownerUserId,
            String id,
            @Nullable JSONObject payload) throws JSONException {
        if (payload == null || dao.findPersonalRecordById(id) != null) {
            return;
        }
        String exerciseId = payload.getString("exerciseId");
        String sessionId = payload.getString("sessionId");
        if (!dao.exerciseVisibleToUser(exerciseId, ownerUserId) || !dao.sessionOwnedBy(sessionId, ownerUserId)) {
            return;
        }
        PersonalRecordEntity entity = new PersonalRecordEntity();
        entity.id = id;
        entity.ownerUserId = ownerUserId;
        entity.exerciseId = exerciseId;
        entity.recordType = parseEnum(payload, "recordType", PersonalRecordType.class, null);
        entity.value = payload.getLong("value");
        entity.weightGrams = optNullableLong(payload, "weightGrams");
        entity.reps = optNullableInt(payload, "reps");
        entity.loadBasis = parseEnum(payload, "loadBasis", LoadBasis.class, LoadBasis.TOTAL);
        entity.sessionId = sessionId;
        String setLogId = optNullableString(payload, "setLogId");
        entity.setLogId = (setLogId != null && dao.setLogExists(setLogId)) ? setLogId : null;
        entity.achievedAt = payload.getLong("achievedAt");
        entity.isBaseline = payload.optBoolean("isBaseline", false);
        entity.syncStatus = SyncStatus.SYNCED;
        dao.insertPersonalRecordIfAbsent(entity);
    }

    public static JSONObject encodeUserAchievement(UserAchievementEntity ua) throws JSONException {
        JSONObject json = new JSONObject();
        json.put("id", ua.id);
        json.put("definitionId", ua.definitionId);
        json.put("tierId", ua.tierId);
        json.put("unlockedAt", ua.unlockedAt);
        putNullableString(json, "sessionId", ua.sessionId);
        return json;
    }

    public static void applyUserAchievementFromServer(
            SyncDao dao,
            String ownerUserId,
            String id,
            @Nullable JSONObject payload) throws JSONException {
        if (payload == null || dao.findUserAchievementById(id) != null) {
            return;
        }
        UserAchievementEntity entity = new UserAchievementEntity();
        entity.id = id;
        entity.ownerUserId = ownerUserId;
        entity.definitionId = payload.getString("definitionId");
        entity.tierId = payload.getString("tierId");
        entity.unlockedAt = payload.getLong("unlockedAt");
        String sessionId = optNullableString(payload, "sessionId");
        entity.sessionId = (sessionId != null && dao.sessionOwnedBy(sessionId, ownerUserId))
                ? sessionId : null;
        entity.syncStatus = SyncStatus.SYNCED;
        dao.insertUserAchievementIfAbsent(entity);
    }

    // ------------------------------------------------------------------ JSON helpers

    private static void putNullableString(JSONObject obj, String key, @Nullable String value)
            throws JSONException {
        obj.put(key, value == null ? JSONObject.NULL : value);
    }

    private static void putNullableLong(JSONObject obj, String key, @Nullable Long value)
            throws JSONException {
        obj.put(key, value == null ? JSONObject.NULL : value);
    }

    private static void putNullableInt(JSONObject obj, String key, @Nullable Integer value)
            throws JSONException {
        obj.put(key, value == null ? JSONObject.NULL : value);
    }

    @Nullable
    private static String optNullableString(JSONObject obj, String key) {
        if (!obj.has(key) || obj.isNull(key)) {
            return null;
        }
        return obj.optString(key, null);
    }

    private static <E extends Enum<E>> E parseEnum(
            JSONObject obj, String key, Class<E> enumType, @Nullable E defaultValue)
            throws JSONException {
        if (!obj.has(key) || obj.isNull(key)) {
            if (defaultValue != null) {
                return defaultValue;
            }
            throw new JSONException("Missing required " + enumType.getSimpleName() + " '" + key + "'");
        }
        Object raw = obj.get(key);
        if (!(raw instanceof String)) {
            throw new JSONException("Expected string for " + enumType.getSimpleName() + " '" + key + "'");
        }
        String text = (String) raw;
        try {
            return Enum.valueOf(enumType, text);
        } catch (IllegalArgumentException e) {
            throw new JSONException("Invalid " + enumType.getSimpleName() + " '" + text + "' for '" + key + "'");
        }
    }

    @Nullable
    private static Long optNullableLong(JSONObject obj, String key) throws JSONException {
        if (!obj.has(key) || obj.isNull(key)) {
            return null;
        }
        Object raw = obj.get(key);
        if (!(raw instanceof Number)) {
            throw new JSONException("Expected numeric long for '" + key + "'");
        }
        return obj.getLong(key);
    }

    @Nullable
    private static Integer optNullableInt(JSONObject obj, String key) throws JSONException {
        if (!obj.has(key) || obj.isNull(key)) {
            return null;
        }
        Object raw = obj.get(key);
        if (!(raw instanceof Number)) {
            throw new JSONException("Expected numeric int for '" + key + "'");
        }
        return obj.getInt(key);
    }
}
