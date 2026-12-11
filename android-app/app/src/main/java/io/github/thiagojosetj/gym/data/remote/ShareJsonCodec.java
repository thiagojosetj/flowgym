package io.github.thiagojosetj.gym.data.remote;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.SideMode;
import io.github.thiagojosetj.gym.domain.model.TrackingType;
import io.github.thiagojosetj.gym.domain.routine.RoutineKind;
import io.github.thiagojosetj.gym.domain.sharing.ShareKind;
import io.github.thiagojosetj.gym.domain.sharing.SharedExerciseSpec;
import io.github.thiagojosetj.gym.domain.sharing.SharedGroupSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedRoutineSlotSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedRoutineSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedSetSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedTemplateExerciseSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedTemplateSnapshot;

/**
 * Serializes and parses whitelisted sharing snapshots between {@code :domain.sharing} models and
 * the {@code /api/v1/shares} JSON contract (ADR-0047).
 */
public final class ShareJsonCodec {

    private ShareJsonCodec() {
    }

    public static JSONObject encodeCreateTemplateRequest(
            SharedTemplateSnapshot template,
            boolean includePlannedWeights,
            boolean includeNotes,
            @Nullable Integer expiresInDays) throws JSONException {
        JSONObject root = new JSONObject();
        root.put("kind", ShareKind.WORKOUT_TEMPLATE.name());
        root.put("includePlannedWeights", includePlannedWeights);
        root.put("includeNotes", includeNotes);
        if (expiresInDays != null) {
            root.put("expiresInDays", expiresInDays);
        }
        root.put("template", encodeTemplate(template));
        return root;
    }

    public static JSONObject encodeCreateRoutineRequest(
            SharedRoutineSnapshot routine,
            boolean includePlannedWeights,
            boolean includeNotes,
            @Nullable Integer expiresInDays) throws JSONException {
        JSONObject root = new JSONObject();
        root.put("kind", ShareKind.ROUTINE.name());
        root.put("includePlannedWeights", includePlannedWeights);
        root.put("includeNotes", includeNotes);
        if (expiresInDays != null) {
            root.put("expiresInDays", expiresInDays);
        }
        root.put("routine", encodeRoutine(routine));
        return root;
    }

    public static JSONObject encodeTemplate(SharedTemplateSnapshot template) throws JSONException {
        JSONObject json = new JSONObject();
        putNullableString(json, "sourceTemplateId", template.sourceTemplateId());
        json.put("name", template.name());
        putNullableString(json, "description", template.description());
        putNullableString(json, "notes", template.notes());

        JSONArray groups = new JSONArray();
        for (SharedGroupSnapshot g : template.groups()) {
            JSONObject obj = new JSONObject();
            obj.put("label", g.label());
            putNullableString(obj, "techniqueCode", g.techniqueCode());
            obj.put("restAfterRoundSeconds", g.restAfterRoundSeconds());
            obj.put("position", g.position());
            groups.put(obj);
        }
        json.put("groups", groups);

        JSONArray exercises = new JSONArray();
        for (SharedTemplateExerciseSnapshot ex : template.exercises()) {
            JSONObject obj = new JSONObject();
            obj.put("position", ex.position());
            putNullableInt(obj, "groupPosition", ex.groupPosition());
            obj.put("restSeconds", ex.restSeconds());
            putNullableString(obj, "notes", ex.notes());
            obj.put("sideMode", ex.sideMode().name());
            putNullableString(obj, "techniqueCode", ex.techniqueCode());
            obj.put("exercise", encodeExercise(ex.exercise()));

            JSONArray sets = new JSONArray();
            for (SharedSetSnapshot s : ex.sets()) {
                JSONObject setObj = new JSONObject();
                setObj.put("position", s.position());
                putNullableInt(setObj, "targetRepsMin", s.targetRepsMin());
                putNullableInt(setObj, "targetRepsMax", s.targetRepsMax());
                putNullableLong(setObj, "targetWeightGrams", s.targetWeightGrams());
                putNullableInt(setObj, "targetDurationSeconds", s.targetDurationSeconds());
                putNullableInt(setObj, "restSeconds", s.restSeconds());
                putNullableString(setObj, "techniqueCode", s.techniqueCode());
                sets.put(setObj);
            }
            obj.put("sets", sets);
            exercises.put(obj);
        }
        json.put("exercises", exercises);
        return json;
    }

    public static JSONObject encodeRoutine(SharedRoutineSnapshot routine) throws JSONException {
        JSONObject json = new JSONObject();
        putNullableString(json, "sourceRoutineId", routine.sourceRoutineId());
        json.put("name", routine.name());
        json.put("kind", routine.kind().name());

        JSONArray slots = new JSONArray();
        for (SharedRoutineSlotSnapshot slot : routine.slots()) {
            JSONObject obj = new JSONObject();
            obj.put("dayIndex", slot.dayIndex());
            putNullableInt(obj, "templateIndex", slot.templateIndex());
            putNullableString(obj, "label", slot.label());
            slots.put(obj);
        }
        json.put("slots", slots);

        JSONArray templates = new JSONArray();
        for (SharedTemplateSnapshot tpl : routine.templates()) {
            templates.put(encodeTemplate(tpl));
        }
        json.put("templates", templates);
        return json;
    }

    public static SharedTemplateSnapshot decodeTemplate(JSONObject json) throws JSONException {
        List<SharedGroupSnapshot> groups = new ArrayList<>();
        JSONArray groupsArr = json.optJSONArray("groups");
        if (groupsArr != null) {
            for (int i = 0; i < groupsArr.length(); i++) {
                JSONObject g = groupsArr.getJSONObject(i);
                groups.add(new SharedGroupSnapshot(
                        reqString(g, "label"),
                        optNullableString(g, "techniqueCode"),
                        g.optInt("restAfterRoundSeconds", 0),
                        g.optInt("position", i)));
            }
        }

        JSONArray exArr = json.getJSONArray("exercises");
        List<SharedTemplateExerciseSnapshot> exercises = new ArrayList<>(exArr.length());
        for (int i = 0; i < exArr.length(); i++) {
            JSONObject ex = exArr.getJSONObject(i);
            JSONArray setsArr = ex.getJSONArray("sets");
            List<SharedSetSnapshot> sets = new ArrayList<>(setsArr.length());
            for (int j = 0; j < setsArr.length(); j++) {
                JSONObject s = setsArr.getJSONObject(j);
                sets.add(new SharedSetSnapshot(
                        s.optInt("position", j),
                        optNullableInt(s, "targetRepsMin"),
                        optNullableInt(s, "targetRepsMax"),
                        optNullableLong(s, "targetWeightGrams"),
                        optNullableInt(s, "targetDurationSeconds"),
                        optNullableInt(s, "restSeconds"),
                        optNullableString(s, "techniqueCode")));
            }
            exercises.add(new SharedTemplateExerciseSnapshot(
                    ex.optInt("position", i),
                    optNullableInt(ex, "groupPosition"),
                    ex.optInt("restSeconds", 0),
                    optNullableString(ex, "notes"),
                    SideMode.valueOf(reqString(ex, "sideMode")),
                    optNullableString(ex, "techniqueCode"),
                    decodeExercise(ex.getJSONObject("exercise")),
                    sets));
        }

        return new SharedTemplateSnapshot(
                optNullableString(json, "sourceTemplateId"),
                reqString(json, "name"),
                optNullableString(json, "description"),
                optNullableString(json, "notes"),
                groups,
                exercises);
    }

    public static SharedRoutineSnapshot decodeRoutine(JSONObject json) throws JSONException {
        JSONArray slotsArr = json.getJSONArray("slots");
        List<SharedRoutineSlotSnapshot> slots = new ArrayList<>(slotsArr.length());
        for (int i = 0; i < slotsArr.length(); i++) {
            JSONObject s = slotsArr.getJSONObject(i);
            slots.add(new SharedRoutineSlotSnapshot(
                    s.getInt("dayIndex"),
                    optNullableInt(s, "templateIndex"),
                    optNullableString(s, "label")));
        }
        JSONArray tplArr = json.getJSONArray("templates");
        List<SharedTemplateSnapshot> templates = new ArrayList<>(tplArr.length());
        for (int i = 0; i < tplArr.length(); i++) {
            templates.add(decodeTemplate(tplArr.getJSONObject(i)));
        }
        return new SharedRoutineSnapshot(
                optNullableString(json, "sourceRoutineId"),
                reqString(json, "name"),
                RoutineKind.valueOf(reqString(json, "kind")),
                slots,
                templates);
    }

    private static JSONObject encodeExercise(SharedExerciseSpec spec) throws JSONException {
        JSONObject obj = new JSONObject();
        putNullableString(obj, "catalogCode", spec.catalogCode());
        obj.put("name", spec.name());
        obj.put("trackingType", spec.trackingType().name());
        obj.put("loadBasis", spec.loadBasis().name());
        obj.put("implementCount", spec.implementCount());
        obj.put("laterality", spec.laterality().name());
        obj.put("primaryMuscleCodes", new JSONArray(spec.primaryMuscleCodes()));
        obj.put("secondaryMuscleCodes", new JSONArray(spec.secondaryMuscleCodes()));
        obj.put("equipmentCodes", new JSONArray(spec.equipmentCodes()));
        putNullableString(obj, "description", spec.description());
        putNullableString(obj, "instructions", spec.instructions());
        putNullableString(obj, "tips", spec.tips());
        putNullableString(obj, "commonMistakes", spec.commonMistakes());
        return obj;
    }

    private static SharedExerciseSpec decodeExercise(JSONObject json) throws JSONException {
        return new SharedExerciseSpec(
                optNullableString(json, "catalogCode"),
                reqString(json, "name"),
                TrackingType.valueOf(reqString(json, "trackingType")),
                LoadBasis.valueOf(reqString(json, "loadBasis")),
                json.optInt("implementCount", 1),
                Laterality.valueOf(reqString(json, "laterality")),
                decodeStringList(json.optJSONArray("primaryMuscleCodes")),
                decodeStringList(json.optJSONArray("secondaryMuscleCodes")),
                decodeStringList(json.optJSONArray("equipmentCodes")),
                optNullableString(json, "description"),
                optNullableString(json, "instructions"),
                optNullableString(json, "tips"),
                optNullableString(json, "commonMistakes"));
    }

    private static List<String> decodeStringList(@Nullable JSONArray arr) throws JSONException {
        List<String> out = new ArrayList<>();
        if (arr == null) {
            return out;
        }
        for (int i = 0; i < arr.length(); i++) {
            if (!arr.isNull(i)) {
                String value = arr.optString(i, null);
                if (value != null && !value.trim().isEmpty()) {
                    out.add(value.trim());
                }
            }
        }
        return out;
    }

    private static String reqString(JSONObject json, String key) throws JSONException {
        if (!json.has(key) || json.isNull(key)) {
            throw new JSONException("Missing required string: " + key);
        }
        Object raw = json.get(key);
        if (!(raw instanceof String)) {
            throw new JSONException("Expected string for: " + key);
        }
        return (String) raw;
    }

    @Nullable
    public static String optNullableString(JSONObject json, String key) {
        if (!json.has(key) || json.isNull(key)) {
            return null;
        }
        String value = json.optString(key, null);
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    @Nullable
    public static Integer optNullableInt(JSONObject json, String key) throws JSONException {
        return (!json.has(key) || json.isNull(key)) ? null : json.getInt(key);
    }

    @Nullable
    public static Long optNullableLong(JSONObject json, String key) throws JSONException {
        return (!json.has(key) || json.isNull(key)) ? null : json.getLong(key);
    }

    private static void putNullableString(JSONObject json, String key, @Nullable String value)
            throws JSONException {
        json.put(key, value == null ? JSONObject.NULL : value);
    }

    private static void putNullableInt(JSONObject json, String key, @Nullable Integer value)
            throws JSONException {
        json.put(key, value == null ? JSONObject.NULL : value);
    }

    private static void putNullableLong(JSONObject json, String key, @Nullable Long value)
            throws JSONException {
        json.put(key, value == null ? JSONObject.NULL : value);
    }
}
