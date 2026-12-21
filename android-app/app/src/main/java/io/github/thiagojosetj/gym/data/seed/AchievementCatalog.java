package io.github.thiagojosetj.gym.data.seed;

import android.content.Context;

import androidx.annotation.WorkerThread;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.dao.AchievementDao;
import io.github.thiagojosetj.gym.data.local.entity.AchievementDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.AchievementTierEntity;

/** Installs the bundled global achievement definitions without changing unlocks. */
public final class AchievementCatalog {
    public static final String ASSET_PATH = "catalog/achievements.json";
    private static final String BENCH_PRESS_ID = "6f81066c-093d-4a60-b555-30c716f99431";
    private static final Set<String> RULES = new HashSet<>(Arrays.asList(
            "SESSION_COUNT", "TRAINING_DAYS", "PLANNED_COUNT", "WORKING_SETS",
            "VOLUME_G", "PR_COUNT", "MAX_LOAD_G"));

    private AchievementCatalog() {}

    @WorkerThread
    public static void install(Context context, AppDatabase database) {
        JSONObject root;
        try (InputStream input = context.getAssets().open(ASSET_PATH);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            root = new JSONObject(new String(output.toByteArray(), StandardCharsets.UTF_8));
        } catch (IOException | JSONException error) {
            throw new IllegalStateException("Cannot read achievement catalog", error);
        }
        List<AchievementDefinitionEntity> definitions = new ArrayList<>();
        List<AchievementTierEntity> tiers = new ArrayList<>();
        try {
            if (root.getInt("version") != 1) throw new IllegalArgumentException("Unknown catalog version");
            JSONArray rows = root.getJSONArray("definitions");
            Set<String> ids = new HashSet<>();
            Set<String> rules = new HashSet<>();
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i);
                AchievementDefinitionEntity d = new AchievementDefinitionEntity();
                d.id = id(row, ids);
                d.code = text(row, "code");
                d.category = text(row, "category");
                d.name = text(row, "name");
                d.description = text(row, "description");
                d.iconKey = text(row, "iconKey");
                d.ruleType = text(row, "ruleType");
                if (!RULES.contains(d.ruleType) || !rules.add(d.ruleType) || !d.code.equals(d.ruleType)) {
                    throw new IllegalArgumentException("Invalid achievement rule");
                }
                JSONObject params = row.getJSONObject("ruleParams");
                if ("MAX_LOAD_G".equals(d.ruleType)) {
                    if (params.length() != 1 || !BENCH_PRESS_ID.equals(params.getString("exerciseId"))) {
                        throw new IllegalArgumentException("Invalid exercise rule");
                    }
                } else if (params.length() != 0) {
                    throw new IllegalArgumentException("Unexpected rule parameters");
                }
                d.ruleParams = params.toString();
                d.sortOrder = row.getInt("sortOrder");
                d.isActive = row.getBoolean("isActive");
                if (d.sortOrder < 0 || !d.isActive) throw new IllegalArgumentException("Invalid definition");
                definitions.add(d);
                JSONArray levels = row.getJSONArray("tiers");
                if (levels.length() != 4) throw new IllegalArgumentException("Four tiers required");
                long previous = 0;
                for (int j = 0; j < levels.length(); j++) {
                    JSONObject level = levels.getJSONObject(j);
                    AchievementTierEntity t = new AchievementTierEntity();
                    t.id = id(level, ids);
                    t.definitionId = d.id;
                    t.level = level.getInt("level");
                    t.name = text(level, "name");
                    t.threshold = level.getLong("threshold");
                    if (t.level != j + 1 || t.threshold <= previous || t.threshold > 1_000_000_000L) {
                        throw new IllegalArgumentException("Invalid achievement threshold");
                    }
                    previous = t.threshold;
                    tiers.add(t);
                }
            }
            if (!rules.equals(RULES)) throw new IllegalArgumentException("Missing achievement rules");
        } catch (JSONException error) {
            throw new IllegalStateException("Invalid achievement catalog", error);
        }
        database.runInTransaction(() -> {
            AchievementDao dao = database.achievementDao();
            Map<String, AchievementDefinitionEntity> existing = new HashMap<>();
            for (AchievementDefinitionEntity d : dao.definitions()) {
                if (d.ownerUserId == null) existing.put(d.id, d);
            }
            List<AchievementDefinitionEntity> changedDefinitions = new ArrayList<>();
            for (AchievementDefinitionEntity d : definitions) {
                AchievementDefinitionEntity old = existing.get(d.id);
                if (old == null || !old.code.equals(d.code) || !old.category.equals(d.category)
                        || !old.name.equals(d.name) || !old.description.equals(d.description)
                        || !old.iconKey.equals(d.iconKey) || !old.ruleType.equals(d.ruleType)
                        || !old.ruleParams.equals(d.ruleParams) || old.sortOrder != d.sortOrder) {
                    changedDefinitions.add(d);
                }
            }
            Map<String, AchievementTierEntity> existingTiers = new HashMap<>();
            for (AchievementTierEntity t : dao.tiers()) existingTiers.put(t.id, t);
            List<AchievementTierEntity> changedTiers = new ArrayList<>();
            for (AchievementTierEntity t : tiers) {
                AchievementTierEntity old = existingTiers.get(t.id);
                if (old == null || !old.definitionId.equals(t.definitionId) || old.level != t.level
                        || !old.name.equals(t.name) || old.threshold != t.threshold) changedTiers.add(t);
            }
            if (!changedDefinitions.isEmpty()) dao.upsertDefinitions(changedDefinitions);
            if (!changedTiers.isEmpty()) dao.upsertTiers(changedTiers);
        });
    }

    private static String text(JSONObject row, String key) throws JSONException {
        String value = row.getString(key);
        if (value.trim().isEmpty()) throw new IllegalArgumentException("Empty catalog field " + key);
        return value;
    }

    private static String id(JSONObject row, Set<String> ids) throws JSONException {
        String id = text(row, "id");
        if (!id.matches("[a-z0-9-]{1,80}") || !ids.add(id)) {
            throw new IllegalArgumentException("Invalid or duplicate achievement id");
        }
        return id;
    }
}
