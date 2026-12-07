package io.github.thiagojosetj.gym.data.local;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteConstraintException;
import android.database.sqlite.SQLiteDatabase;

import androidx.room.Room;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import io.github.thiagojosetj.gym.data.local.entity.BodyMetricDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.TrainingTechniqueEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserSettingEntity;

/**
 * Real migration coverage on the JVM: builds databases at versions 1 through 8 from the exported
 * schemas, inserts representative user rows at each version, and opens them with Room through v9.
 * Room runs every migration in turn and validates the resulting schema, proving both structural
 * correctness and that existing user data survives every step.
 *
 * <p>Room's own MigrationTestHelper would be the usual tool, but it cannot run under Robolectric on
 * Windows (ADR-0012), and this test does the same job without it.
 */
@RunWith(AndroidJUnit4.class)
public class MigrationTest {

    private static final String DB_NAME = "migration-test.db";
    private static final String TEMPLATE_ID = "tpl-1";
    private static final String SET_ID = "set-1";

    private static final Migration[] ALL_MIGRATIONS = new Migration[]{
            AppDatabase.MIGRATION_1_2,
            AppDatabase.MIGRATION_2_3,
            AppDatabase.MIGRATION_3_4,
            AppDatabase.MIGRATION_4_5,
            AppDatabase.MIGRATION_5_6,
            AppDatabase.MIGRATION_6_7,
            AppDatabase.MIGRATION_7_8,
            AppDatabase.MIGRATION_8_9
    };

    private AppDatabase database;
    private final List<String> createdDbNames = new ArrayList<>();

    @FunctionalInterface
    private interface DatabaseSeeder {
        void seed(SQLiteDatabase db);
    }

    @After
    public void tearDown() {
        if (database != null) {
            database.close();
            database = null;
        }
        Context context = ApplicationProvider.getApplicationContext();
        context.getDatabasePath(DB_NAME).delete();
        for (String dbName : createdDbNames) {
            context.getDatabasePath(dbName).delete();
        }
        createdDbNames.clear();
    }

    @Test
    public void migratesFromVersion1KeepingTemplatesAndAddingTechniquesAndSettings() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        File file = context.getDatabasePath(DB_NAME);
        createVersion1Database(file);

        database = Room.databaseBuilder(context, AppDatabase.class, DB_NAME)
                .addMigrations(ALL_MIGRATIONS)
                .allowMainThreadQueries()
                .build();
        // Opening runs every migration and validates the schema against the current version.
        assertEquals(AppDatabase.VERSION, database.getOpenHelper().getWritableDatabase().getVersion());

        // The planned set survived and its new column starts empty (a normal working set).
        try (Cursor cursor = database.getOpenHelper().getReadableDatabase()
                .query("SELECT id, technique_id, target_reps_min FROM template_set WHERE id = '" + SET_ID + "'")) {
            assertTrue(cursor.moveToFirst());
            assertEquals(SET_ID, cursor.getString(0));
            assertTrue(cursor.isNull(1));
            assertEquals(12, cursor.getInt(2));
        }
        assertEquals(1, count("SELECT COUNT(*) FROM workout_template WHERE id = '" + TEMPLATE_ID + "'"));

        // The new tables work: a technique can be linked to the migrated set.
        TrainingTechniqueEntity technique = new TrainingTechniqueEntity();
        technique.id = "t-warmup";
        technique.code = "AQ";
        technique.name = "Aquecimento";
        technique.countsAsWorkingSet = false;
        database.runInTransaction(() ->
                database.getOpenHelper().getWritableDatabase().execSQL(
                        "INSERT INTO training_technique (id, code, name, scope, counts_as_working_set,"
                                + " sort_order, is_active, created_at, updated_at)"
                                + " VALUES ('t-warmup', 'AQ', 'Aquecimento', 'SET', 0, 0, 1, 0, 0)"));
        database.getOpenHelper().getWritableDatabase().execSQL(
                "UPDATE template_set SET technique_id = 't-warmup' WHERE id = '" + SET_ID + "'");
        assertEquals(1, count("SELECT COUNT(*) FROM template_set WHERE technique_id = 't-warmup'"));

        database.userSettingDao().upsert(new UserSettingEntity("user-1",
                UserSettingEntity.KEY_REST_DEFAULT_SECONDS, "120", 0));
        assertEquals(1, count("SELECT COUNT(*) FROM user_setting WHERE owner_user_id = 'user-1'"));
        assertNull(database.metadataDao().get("nothing-here")); // sanity: old DAOs still work

        // v3: a session can be recorded against the migrated template, and its children cascade.
        SupportSQLiteDatabase db = database.getOpenHelper().getWritableDatabase();
        db.execSQL("INSERT INTO workout_session (id, owner_user_id, template_id, name, status, started_at,"
                + " time_zone, local_date, total_paused_ms, created_at, updated_at, sync_status)"
                + " VALUES ('s-1', 'user-1', '" + TEMPLATE_ID + "', 'Push A', 'ACTIVE', 10,"
                + " 'America/Sao_Paulo', '2026-09-25', 0, 10, 10, 'PENDING')");
        db.execSQL("INSERT INTO session_pause (id, session_id, started_at) VALUES ('p-1', 's-1', 20)");
        db.execSQL("INSERT INTO session_exercise (id, session_id, exercise_id, position, exercise_name,"
                + " tracking_type, load_basis, implement_count, laterality, side_mode, rest_seconds)"
                + " VALUES ('se-1', 's-1', 'ex-1', 0, 'Supino', 'WEIGHT_REPS', 'TOTAL', 1, 'BILATERAL',"
                + " 'COMBINED', 90)");
        db.execSQL("INSERT INTO set_log (id, session_exercise_id, position, planned_rest_seconds, status)"
                + " VALUES ('sl-1', 'se-1', 0, 90, 'PENDING')");
        assertEquals(1, count("SELECT COUNT(*) FROM set_log WHERE session_exercise_id = 'se-1'"));

        db.execSQL("DELETE FROM workout_session WHERE id = 's-1'");
        assertEquals(0, count("SELECT COUNT(*) FROM session_exercise"));
        assertEquals(0, count("SELECT COUNT(*) FROM session_pause"));
        assertEquals(0, count("SELECT COUNT(*) FROM set_log"));

        // v5: body_weight definition is seeded, values follow unique metric-per-measurement, and cascade on delete.
        try (Cursor def = db.query("SELECT id, unit FROM body_metric_definition WHERE code = 'body_weight'")) {
            assertTrue(def.moveToFirst());
            assertEquals("g", def.getString(1));
        }
        db.execSQL("INSERT INTO body_measurement (id, owner_user_id, measured_at, local_date, source,"
                + " created_at, updated_at, sync_status)"
                + " VALUES ('bm-1', 'user-1', 100, '2026-09-25', 'MANUAL', 100, 100, 'PENDING')");
        db.execSQL("INSERT INTO body_metric_value (id, measurement_id, metric_id, value)"
                + " VALUES ('bmv-1', 'bm-1', 'b8c4f1d2-6e9a-4f3c-9b2d-1a7e5c8d3f01', 80500.0)");
        boolean duplicateRejected = false;
        try {
            db.execSQL("INSERT INTO body_metric_value (id, measurement_id, metric_id, value)"
                    + " VALUES ('bmv-2', 'bm-1', 'b8c4f1d2-6e9a-4f3c-9b2d-1a7e5c8d3f01', 81000.0)");
        } catch (SQLiteConstraintException expected) {
            duplicateRejected = true;
        }
        assertTrue("unique index on (measurement_id, metric_id) must reject duplicates", duplicateRejected);
        db.execSQL("DELETE FROM body_measurement WHERE id = 'bm-1'");
        assertEquals(0, count("SELECT COUNT(*) FROM body_metric_value"));

        // v6: personal_record preserves load_basis/is_baseline, sets set_log_id NULL when set is
        // deleted, and cascades when workout_session is deleted.
        db.execSQL("INSERT INTO workout_session (id, owner_user_id, template_id, name, status, started_at,"
                + " time_zone, local_date, total_paused_ms, created_at, updated_at, sync_status)"
                + " VALUES ('s-pr', 'user-1', '" + TEMPLATE_ID + "', 'Push A', 'COMPLETED', 20,"
                + " 'America/Sao_Paulo', '2026-09-26', 0, 20, 20, 'PENDING')");
        db.execSQL("INSERT INTO session_exercise (id, session_id, exercise_id, position, exercise_name,"
                + " tracking_type, load_basis, implement_count, laterality, side_mode, rest_seconds)"
                + " VALUES ('se-pr', 's-pr', 'ex-1', 0, 'Supino', 'WEIGHT_REPS', 'PER_IMPLEMENT',"
                + " 2, 'BILATERAL', 'COMBINED', 90)");
        db.execSQL("INSERT INTO set_log (id, session_exercise_id, position, planned_rest_seconds, status,"
                + " weight_g, reps) VALUES ('sl-pr', 'se-pr', 0, 90, 'COMPLETED', 20000, 10)");
        db.execSQL("INSERT INTO personal_record (id, owner_user_id, exercise_id, record_type, value,"
                + " weight_g, reps, load_basis, session_id, set_log_id, achieved_at, is_baseline)"
                + " VALUES ('pr-1', 'user-1', 'ex-1', 'MAX_WEIGHT', 20000, NULL, 10,"
                + " 'PER_IMPLEMENT', 's-pr', 'sl-pr', 20, 1)");
        try (Cursor pr = db.query("SELECT load_basis, is_baseline, set_log_id FROM personal_record"
                + " WHERE id = 'pr-1'")) {
            assertTrue(pr.moveToFirst());
            assertEquals("PER_IMPLEMENT", pr.getString(0));
            assertEquals(1, pr.getInt(1));
            assertEquals("sl-pr", pr.getString(2));
        }
        db.execSQL("DELETE FROM set_log WHERE id = 'sl-pr'");
        try (Cursor prAfterSetDelete = db.query("SELECT set_log_id FROM personal_record WHERE id = 'pr-1'")) {
            assertTrue(prAfterSetDelete.moveToFirst());
            assertTrue(prAfterSetDelete.isNull(0));
        }
        db.execSQL("DELETE FROM workout_session WHERE id = 's-pr'");
        assertEquals(0, count("SELECT COUNT(*) FROM personal_record"));

        // v7: routine, unique slot index + CASCADE, adjustment ON DELETE SET NULL on session,
        // goal table, and nullable workout_session.routine_id / routine_date columns.
        db.execSQL("INSERT INTO routine (id, owner_user_id, name, kind, anchor_date, is_active,"
                + " reminder_enabled, reminder_time, reminder_lead_minutes, created_at, updated_at, sync_status)"
                + " VALUES ('r-1', 'user-1', 'Push/Pull', 'CYCLE', '2026-09-21', 1, 1, '07:30', 15, 30, 30, 'PENDING')");
        db.execSQL("INSERT INTO routine_slot (id, routine_id, day_index, template_id, label)"
                + " VALUES ('rs-1', 'r-1', 0, '" + TEMPLATE_ID + "', 'Push')");
        boolean duplicateDayRejected = false;
        try {
            db.execSQL("INSERT INTO routine_slot (id, routine_id, day_index, template_id, label)"
                    + " VALUES ('rs-dup', 'r-1', 0, NULL, 'Descanso')");
        } catch (SQLiteConstraintException expected) {
            duplicateDayRejected = true;
        }
        assertTrue("unique index on (routine_id, day_index) must reject duplicates",
                duplicateDayRejected);

        db.execSQL("INSERT INTO workout_session (id, owner_user_id, template_id, routine_id, routine_date,"
                + " name, status, started_at, time_zone, local_date, total_paused_ms, created_at, updated_at, sync_status)"
                + " VALUES ('s-r1', 'user-1', '" + TEMPLATE_ID + "', 'r-1', '2026-09-21',"
                + " 'Push A', 'COMPLETED', 30, 'America/Sao_Paulo', '2026-09-21', 0, 30, 30, 'PENDING')");
        db.execSQL("INSERT INTO routine_adjustment (id, routine_id, kind, effective_date, days,"
                + " template_id, session_id, created_at)"
                + " VALUES ('ra-1', 'r-1', 'SUBSTITUTE', '2026-09-21', 0, '" + TEMPLATE_ID + "', 's-r1', 35)");

        db.execSQL("DELETE FROM workout_session WHERE id = 's-r1'");
        try (Cursor adj = db.query("SELECT session_id FROM routine_adjustment WHERE id = 'ra-1'")) {
            assertTrue(adj.moveToFirst());
            assertTrue("ON DELETE SET NULL on routine_adjustment.session_id", adj.isNull(0));
        }

        db.execSQL("DELETE FROM routine WHERE id = 'r-1'");
        assertEquals(0, count("SELECT COUNT(*) FROM routine_slot"));
        assertEquals(0, count("SELECT COUNT(*) FROM routine_adjustment"));

        db.execSQL("INSERT INTO goal (id, owner_user_id, kind, target, starts_on, ends_on,"
                + " is_active, created_at, updated_at, sync_status)"
                + " VALUES ('g-1', 'user-1', 'SESSIONS_PER_WEEK', 4, '2026-09-21', NULL, 1, 30, 30, 'PENDING')");
        assertEquals(1, count("SELECT COUNT(*) FROM goal WHERE id = 'g-1'"));

        // v8: template_exercise.technique_id (ON DELETE SET NULL), session_exercise.technique_id,
        // and achievement_definition / achievement_tier / user_achievement (ON DELETE SET NULL on session).
        db.execSQL("INSERT INTO training_technique (id, code, name, scope, counts_as_working_set,"
                + " sort_order, is_active, created_at, updated_at)"
                + " VALUES ('t-pyr', 'PIR', 'Pirâmide crescente', 'EXERCISE', 1, 1, 1, 0, 0)");
        db.execSQL("UPDATE template_exercise SET technique_id = 't-pyr' WHERE id = 'te-1'");
        db.execSQL("DELETE FROM training_technique WHERE id = 't-pyr'");
        try (Cursor te = db.query("SELECT technique_id FROM template_exercise WHERE id = 'te-1'")) {
            assertTrue(te.moveToFirst());
            assertTrue("ON DELETE SET NULL on template_exercise.technique_id", te.isNull(0));
        }

        db.execSQL("INSERT INTO achievement_definition (id, owner_user_id, code, category, name,"
                + " description, icon_key, rule_type, exercise_id, sort_order, is_active)"
                + " VALUES ('ad-1', NULL, 'EXP_SESSIONS', 'EXPERIENCE', 'Consistente',"
                + " 'Conclua treinos', 'ic_medal', 'TOTAL_SESSIONS', NULL, 1, 1)");
        db.execSQL("INSERT INTO achievement_tier (id, definition_id, level, name, threshold)"
                + " VALUES ('at-1', 'ad-1', 1, 'Bronze', 1)");
        db.execSQL("INSERT INTO workout_session (id, owner_user_id, template_id, name, status,"
                + " started_at, time_zone, local_date, total_paused_ms, created_at, updated_at, sync_status)"
                + " VALUES ('s-ach', 'user-1', '" + TEMPLATE_ID + "', 'Push A', 'COMPLETED',"
                + " 40, 'America/Sao_Paulo', '2026-09-21', 0, 40, 40, 'PENDING')");
        db.execSQL("INSERT INTO user_achievement (id, owner_user_id, definition_id, tier_id,"
                + " unlocked_at, session_id)"
                + " VALUES ('ua-1', 'user-1', 'ad-1', 'at-1', 45, 's-ach')");

        boolean duplicateUnlockRejected = false;
        try {
            db.execSQL("INSERT INTO user_achievement (id, owner_user_id, definition_id, tier_id,"
                    + " unlocked_at, session_id)"
                    + " VALUES ('ua-dup', 'user-1', 'ad-1', 'at-1', 50, 's-ach')");
        } catch (SQLiteConstraintException expected) {
            duplicateUnlockRejected = true;
        }
        assertTrue("unique index on (owner_user_id, tier_id) must reject duplicates",
                duplicateUnlockRejected);

        db.execSQL("DELETE FROM workout_session WHERE id = 's-ach'");
        try (Cursor ua = db.query("SELECT session_id FROM user_achievement WHERE id = 'ua-1'")) {
            assertTrue(ua.moveToFirst());
            assertTrue("ON DELETE SET NULL must preserve unlocked achievement when session row is deleted",
                    ua.isNull(0));
        }
        db.execSQL("DELETE FROM achievement_definition WHERE id = 'ad-1'");
        assertEquals(0, count("SELECT COUNT(*) FROM achievement_tier"));
        assertEquals(0, count("SELECT COUNT(*) FROM user_achievement"));

        // v9: sync_state, sync_conflict (with user/resolved_at indices), and default sync_status =
        // 'PENDING' on routine_adjustment, personal_record, and user_achievement.
        db.execSQL("INSERT INTO sync_state (scope, cursor, last_success_at, updated_at)"
                + " VALUES ('user:user-1', 12, 1000, 1000)");
        assertEquals(1, count("SELECT COUNT(*) FROM sync_state WHERE scope = 'user:user-1' AND cursor = 12"));

        db.execSQL("INSERT INTO sync_conflict (id, owner_user_id, entity_type, entity_id, strategy,"
                + " local_payload, server_version, summary, created_at, resolved_at)"
                + " VALUES ('sc-1', 'user-1', 'workout_session', 's-1', 'SERVER_WINS_ARCHIVE_LOCAL',"
                + " '{\"id\":\"s-1\"}', 2, 'Conflito de sessão', 1000, NULL)");
        assertEquals(1, database.syncDao().countUnresolvedConflicts("user-1"));
        assertEquals(1, database.syncDao().markConflictResolved("sc-1", "user-1", 1100));
        assertEquals(0, database.syncDao().countUnresolvedConflicts("user-1"));

        db.execSQL("INSERT INTO workout_session (id, owner_user_id, template_id, name, status,"
                + " started_at, time_zone, local_date, total_paused_ms, created_at, updated_at, sync_status)"
                + " VALUES ('s-v9', 'user-1', '" + TEMPLATE_ID + "', 'Push A', 'COMPLETED',"
                + " 50, 'America/Sao_Paulo', '2026-09-21', 0, 50, 50, 'PENDING')");
        db.execSQL("INSERT INTO routine (id, owner_user_id, name, kind, anchor_date, is_active,"
                + " reminder_enabled, reminder_time, reminder_lead_minutes, created_at, updated_at, sync_status)"
                + " VALUES ('r-v9', 'user-1', 'Push/Pull', 'CYCLE', '2026-09-21', 1, 0, '07:00', 0, 50, 50, 'PENDING')");
        db.execSQL("INSERT INTO routine_adjustment (id, routine_id, kind, effective_date, days,"
                + " template_id, session_id, created_at)"
                + " VALUES ('ra-v9', 'r-v9', 'SKIP', '2026-09-21', 0, NULL, 's-v9', 55)");
        db.execSQL("INSERT INTO personal_record (id, owner_user_id, exercise_id, record_type, value,"
                + " weight_g, reps, load_basis, session_id, set_log_id, achieved_at, is_baseline)"
                + " VALUES ('pr-v9', 'user-1', 'ex-1', 'MAX_WEIGHT', 10000, NULL, 10, 'TOTAL', 's-v9', NULL, 55, 1)");
        db.execSQL("INSERT INTO achievement_definition (id, owner_user_id, code, category, name,"
                + " description, icon_key, rule_type, exercise_id, sort_order, is_active)"
                + " VALUES ('ad-v9', NULL, 'EXP_V9', 'EXPERIENCE', 'Consistente',"
                + " 'Conclua treinos', 'ic_medal', 'TOTAL_SESSIONS', NULL, 1, 1)");
        db.execSQL("INSERT INTO achievement_tier (id, definition_id, level, name, threshold)"
                + " VALUES ('at-v9', 'ad-v9', 1, 'Bronze', 1)");
        db.execSQL("INSERT INTO user_achievement (id, owner_user_id, definition_id, tier_id,"
                + " unlocked_at, session_id)"
                + " VALUES ('ua-v9', 'user-1', 'ad-v9', 'at-v9', 55, 's-v9')");

        try (Cursor c = db.query("SELECT sync_status FROM routine_adjustment WHERE id = 'ra-v9'")) {
            assertTrue(c.moveToFirst());
            assertEquals("PENDING", c.getString(0));
        }
        try (Cursor c = db.query("SELECT sync_status FROM personal_record WHERE id = 'pr-v9'")) {
            assertTrue(c.moveToFirst());
            assertEquals("PENDING", c.getString(0));
        }
        try (Cursor c = db.query("SELECT sync_status FROM user_achievement WHERE id = 'ua-v9'")) {
            assertTrue(c.moveToFirst());
            assertEquals("PENDING", c.getString(0));
        }
    }

    @Test
    public void migratesFromVersion2PreservingTechniquesAndSettings() throws Exception {
        database = migrateFrom(2, db -> {
            seedBaseUserAndTemplate(db);
            seedV2TechniqueAndSettings(db);
        });
        SupportSQLiteDatabase db = database.getOpenHelper().getReadableDatabase();
        try (Cursor c = db.query("SELECT code, counts_as_working_set FROM training_technique WHERE id = 't-warmup'")) {
            assertTrue(c.moveToFirst());
            assertEquals("AQ", c.getString(0));
            assertEquals(0, c.getInt(1));
        }
        try (Cursor c = db.query("SELECT technique_id, target_reps_min FROM template_set WHERE id = '" + SET_ID + "'")) {
            assertTrue(c.moveToFirst());
            assertEquals("t-warmup", c.getString(0));
            assertEquals(12, c.getInt(1));
        }
        try (Cursor c = db.query("SELECT value FROM user_setting WHERE owner_user_id = 'user-1' AND setting_key = '"
                + UserSettingEntity.KEY_REST_DEFAULT_SECONDS + "'")) {
            assertTrue(c.moveToFirst());
            assertEquals("120", c.getString(0));
        }
    }

    @Test
    public void migratesFromVersion3PreservingSessionsPausesAndSetLogs() throws Exception {
        database = migrateFrom(3, db -> {
            seedBaseUserAndTemplate(db);
            seedV2TechniqueAndSettings(db);
            seedV3SessionHierarchy(db, "s-v3", "se-v3", "sl-v3", "2026-09-20", null, null);
            db.execSQL("INSERT INTO session_pause (id, session_id, started_at, ended_at)"
                    + " VALUES ('p-v3', 's-v3', 1500, 1800)");
            db.execSQL("INSERT INTO set_log (id, session_exercise_id, parent_set_id, position,"
                    + " planned_rest_seconds, weight_g, reps, status, completed_at)"
                    + " VALUES ('sl-v3-drop', 'se-v3', 'sl-v3', 1, 0, 60000, 8, 'COMPLETED', 2100)");
        });
        SupportSQLiteDatabase db = database.getOpenHelper().getReadableDatabase();
        try (Cursor c = db.query("SELECT name, local_date, routine_id, routine_date FROM workout_session WHERE id = 's-v3'")) {
            assertTrue(c.moveToFirst());
            assertEquals("Push A", c.getString(0));
            assertEquals("2026-09-20", c.getString(1));
            assertTrue(c.isNull(2));
            assertTrue(c.isNull(3));
        }
        try (Cursor c = db.query("SELECT started_at, ended_at FROM session_pause WHERE id = 'p-v3'")) {
            assertTrue(c.moveToFirst());
            assertEquals(1500L, c.getLong(0));
            assertEquals(1800L, c.getLong(1));
        }
        try (Cursor c = db.query("SELECT group_id, technique_id, load_basis FROM session_exercise WHERE id = 'se-v3'")) {
            assertTrue(c.moveToFirst());
            assertTrue(c.isNull(0));
            assertTrue(c.isNull(1));
            assertEquals("PER_IMPLEMENT", c.getString(2));
        }
        try (Cursor c = db.query("SELECT parent_set_id, weight_g, reps FROM set_log WHERE id = 'sl-v3-drop'")) {
            assertTrue(c.moveToFirst());
            assertEquals("sl-v3", c.getString(0));
            assertEquals(60000L, c.getLong(1));
            assertEquals(8, c.getInt(2));
        }
    }

    @Test
    public void migratesFromVersion4PreservingExerciseGroupsAndSeedingBodyWeight() throws Exception {
        database = migrateFrom(4, db -> {
            seedBaseUserAndTemplate(db);
            seedV2TechniqueAndSettings(db);
            seedV3SessionHierarchy(db, "s-v4", "se-v4", "sl-v4", "2026-09-21", null, null);
            db.execSQL("INSERT INTO template_exercise_group (id, template_id, label, technique_id,"
                    + " rest_after_round_s, position) VALUES ('teg-1', '" + TEMPLATE_ID + "', 'A', 't-warmup', 90, 0)");
            db.execSQL("UPDATE template_exercise SET group_id = 'teg-1' WHERE id = 'te-1'");
            db.execSQL("INSERT INTO session_exercise_group (id, session_id, label, technique_id,"
                    + " technique_code, rest_after_round_s, position)"
                    + " VALUES ('seg-1', 's-v4', 'A', 't-warmup', 'AQ', 90, 0)");
            db.execSQL("UPDATE session_exercise SET group_id = 'seg-1' WHERE id = 'se-v4'");
        });
        SupportSQLiteDatabase db = database.getOpenHelper().getReadableDatabase();
        try (Cursor c = db.query("SELECT group_id FROM template_exercise WHERE id = 'te-1'")) {
            assertTrue(c.moveToFirst());
            assertEquals("teg-1", c.getString(0));
        }
        try (Cursor c = db.query("SELECT group_id FROM session_exercise WHERE id = 'se-v4'")) {
            assertTrue(c.moveToFirst());
            assertEquals("seg-1", c.getString(0));
        }
        try (Cursor c = db.query("SELECT id, unit FROM body_metric_definition WHERE code = 'body_weight'")) {
            assertTrue(c.moveToFirst());
            assertEquals(BodyMetricDefinitionEntity.BODY_WEIGHT_ID, c.getString(0));
            assertEquals("g", c.getString(1));
        }
    }

    @Test
    public void migratesFromVersion5PreservingBodyMeasurementsAndValues() throws Exception {
        database = migrateFrom(5, db -> {
            seedBaseUserAndTemplate(db);
            seedV2TechniqueAndSettings(db);
            seedV3SessionHierarchy(db, "s-v5", "se-v5", "sl-v5", "2026-09-21", null, null);
            seedV5BodyMeasurement(db);
        });
        SupportSQLiteDatabase db = database.getOpenHelper().getReadableDatabase();
        try (Cursor c = db.query("SELECT owner_user_id, local_date, notes FROM body_measurement WHERE id = 'bm-v5'")) {
            assertTrue(c.moveToFirst());
            assertEquals("user-1", c.getString(0));
            assertEquals("2026-09-21", c.getString(1));
            assertEquals("Em jejum", c.getString(2));
        }
        try (Cursor c = db.query("SELECT metric_id, value FROM body_metric_value WHERE id = 'bmv-v5'")) {
            assertTrue(c.moveToFirst());
            assertEquals(BodyMetricDefinitionEntity.BODY_WEIGHT_ID, c.getString(0));
            assertEquals(81250.0, c.getDouble(1), 0.001);
        }
    }

    @Test
    public void migratesFromVersion6PreservingPersonalRecordsAndBackfillingSyncStatus() throws Exception {
        database = migrateFrom(6, db -> {
            seedBaseUserAndTemplate(db);
            seedV2TechniqueAndSettings(db);
            seedV3SessionHierarchy(db, "s-v6", "se-v6", "sl-v6", "2026-09-21", null, null);
            seedV5BodyMeasurement(db);
            seedV6PersonalRecord(db, "pr-v6", "s-v6", "sl-v6");
        });
        SupportSQLiteDatabase db = database.getOpenHelper().getReadableDatabase();
        try (Cursor c = db.query("SELECT value, load_basis, is_baseline, set_log_id, sync_status"
                + " FROM personal_record WHERE id = 'pr-v6'")) {
            assertTrue(c.moveToFirst());
            assertEquals(20000L, c.getLong(0));
            assertEquals("PER_IMPLEMENT", c.getString(1));
            assertEquals(1, c.getInt(2));
            assertEquals("sl-v6", c.getString(3));
            assertEquals("PENDING", c.getString(4));
        }
    }

    @Test
    public void migratesFromVersion7PreservingRoutinesAdjustmentsGoalsAndSessionLinkage() throws Exception {
        database = migrateFrom(7, db -> {
            seedBaseUserAndTemplate(db);
            seedV2TechniqueAndSettings(db);
            seedV7RoutineGoalAndSession(db);
            seedV5BodyMeasurement(db);
            seedV6PersonalRecord(db, "pr-v7", "s-v7", "sl-v7");
        });
        SupportSQLiteDatabase db = database.getOpenHelper().getReadableDatabase();
        try (Cursor c = db.query("SELECT name, kind, is_active, reminder_time FROM routine WHERE id = 'r-v7'")) {
            assertTrue(c.moveToFirst());
            assertEquals("Upper / Lower", c.getString(0));
            assertEquals("CYCLE", c.getString(1));
            assertEquals(1, c.getInt(2));
            assertEquals("07:30", c.getString(3));
        }
        try (Cursor c = db.query("SELECT template_id, label FROM routine_slot WHERE id = 'rs-v7'")) {
            assertTrue(c.moveToFirst());
            assertEquals(TEMPLATE_ID, c.getString(0));
            assertEquals("Upper", c.getString(1));
        }
        try (Cursor c = db.query("SELECT kind, effective_date, session_id, sync_status"
                + " FROM routine_adjustment WHERE id = 'ra-v7'")) {
            assertTrue(c.moveToFirst());
            assertEquals("SUBSTITUTE", c.getString(0));
            assertEquals("2026-09-21", c.getString(1));
            assertEquals("s-v7", c.getString(2));
            assertEquals("PENDING", c.getString(3));
        }
        try (Cursor c = db.query("SELECT kind, target, is_active FROM goal WHERE id = 'g-v7'")) {
            assertTrue(c.moveToFirst());
            assertEquals("SESSIONS_PER_WEEK", c.getString(0));
            assertEquals(4, c.getInt(1));
            assertEquals(1, c.getInt(2));
        }
        try (Cursor c = db.query("SELECT routine_id, routine_date FROM workout_session WHERE id = 's-v7'")) {
            assertTrue(c.moveToFirst());
            assertEquals("r-v7", c.getString(0));
            assertEquals("2026-09-21", c.getString(1));
        }
    }

    @Test
    public void migratesFromVersion8PreservingExerciseTechniquesAndUserAchievements() throws Exception {
        database = migrateFrom(8, db -> {
            seedBaseUserAndTemplate(db);
            seedV2TechniqueAndSettings(db);
            seedV7RoutineGoalAndSession(db);
            seedV6PersonalRecord(db, "pr-v8", "s-v7", "sl-v7");
            db.execSQL("INSERT INTO training_technique (id, code, name, scope, counts_as_working_set,"
                    + " sort_order, is_active, created_at, updated_at)"
                    + " VALUES ('t-pyr', 'PIR', 'Pirâmide crescente', 'EXERCISE', 1, 1, 1, 0, 0)");
            db.execSQL("UPDATE template_exercise SET technique_id = 't-pyr' WHERE id = 'te-1'");
            db.execSQL("UPDATE session_exercise SET technique_id = 't-pyr' WHERE id = 'se-v7'");
            db.execSQL("INSERT INTO achievement_definition (id, owner_user_id, code, category, name,"
                    + " description, icon_key, rule_type, exercise_id, sort_order, is_active)"
                    + " VALUES ('ad-v8', NULL, 'EXP_SESSIONS', 'EXPERIENCE', 'Consistente',"
                    + " 'Conclua treinos', 'ic_medal', 'TOTAL_SESSIONS', NULL, 1, 1)");
            db.execSQL("INSERT INTO achievement_tier (id, definition_id, level, name, threshold)"
                    + " VALUES ('at-v8', 'ad-v8', 1, 'Bronze', 1)");
            db.execSQL("INSERT INTO user_achievement (id, owner_user_id, definition_id, tier_id,"
                    + " unlocked_at, session_id)"
                    + " VALUES ('ua-v8', 'user-1', 'ad-v8', 'at-v8', 2500, 's-v7')");
        });
        SupportSQLiteDatabase db = database.getOpenHelper().getReadableDatabase();
        try (Cursor c = db.query("SELECT technique_id FROM template_exercise WHERE id = 'te-1'")) {
            assertTrue(c.moveToFirst());
            assertEquals("t-pyr", c.getString(0));
        }
        try (Cursor c = db.query("SELECT technique_id FROM session_exercise WHERE id = 'se-v7'")) {
            assertTrue(c.moveToFirst());
            assertEquals("t-pyr", c.getString(0));
        }
        try (Cursor c = db.query("SELECT tier_id, unlocked_at, session_id, sync_status"
                + " FROM user_achievement WHERE id = 'ua-v8'")) {
            assertTrue(c.moveToFirst());
            assertEquals("at-v8", c.getString(0));
            assertEquals(2500L, c.getLong(1));
            assertEquals("s-v7", c.getString(2));
            assertEquals("PENDING", c.getString(3));
        }
        try (Cursor c = db.query("SELECT sync_status FROM routine_adjustment WHERE id = 'ra-v7'")) {
            assertTrue(c.moveToFirst());
            assertEquals("PENDING", c.getString(0));
        }
        try (Cursor c = db.query("SELECT sync_status FROM personal_record WHERE id = 'pr-v8'")) {
            assertTrue(c.moveToFirst());
            assertEquals("PENDING", c.getString(0));
        }
    }

    private AppDatabase migrateFrom(int fromVersion, DatabaseSeeder seeder) throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        String dbName = "migration-v" + fromVersion + "-test.db";
        createdDbNames.add(dbName);
        File file = context.getDatabasePath(dbName);
        createDatabaseAtVersion(file, fromVersion, seeder);

        AppDatabase migrated = Room.databaseBuilder(context, AppDatabase.class, dbName)
                .addMigrations(ALL_MIGRATIONS)
                .allowMainThreadQueries()
                .build();
        assertEquals(AppDatabase.VERSION, migrated.getOpenHelper().getWritableDatabase().getVersion());
        return migrated;
    }

    /** Creates the v1 database exactly as Room would have left it (schema + identity hash). */
    private static void createVersion1Database(File file) throws Exception {
        createDatabaseAtVersion(file, 1, MigrationTest::seedBaseUserAndTemplate);
    }

    /** Creates a database at {@code version} from its exported Room schema and runs {@code seeder}. */
    private static void createDatabaseAtVersion(File file, int version, DatabaseSeeder seeder)
            throws Exception {
        File schemaFile = new File("schemas/" + AppDatabase.class.getName() + "/" + version + ".json");
        assertTrue("v" + version + " schema must stay in the repository", schemaFile.exists());
        JSONObject schema = new JSONObject(
                new String(Files.readAllBytes(schemaFile.toPath()), StandardCharsets.UTF_8))
                .getJSONObject("database");

        file.getParentFile().mkdirs();
        file.delete();
        SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(file, null);
        try {
            db.execSQL("PRAGMA foreign_keys = ON");
            db.beginTransaction();
            JSONArray entities = schema.getJSONArray("entities");
            for (int i = 0; i < entities.length(); i++) {
                JSONObject entity = entities.getJSONObject(i);
                String table = entity.getString("tableName");
                db.execSQL(entity.getString("createSql").replace("${TABLE_NAME}", table));
                JSONArray indices = entity.optJSONArray("indices");
                for (int j = 0; indices != null && j < indices.length(); j++) {
                    db.execSQL(indices.getJSONObject(j).getString("createSql").replace("${TABLE_NAME}", table));
                }
            }
            // Room checks this table on open; without the version's hash it refuses the database.
            db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)");
            db.execSQL("INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, ?)",
                    new Object[]{schema.getString("identityHash")});

            seeder.seed(db);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
            db.setVersion(version);
            db.close();
        }
    }

    private static void seedBaseUserAndTemplate(SQLiteDatabase db) {
        db.execSQL("INSERT INTO app_metadata (meta_key, meta_value) VALUES ('current_user_id', 'user-1')");
        db.execSQL("INSERT INTO user_profile (id, is_local, created_at, updated_at)"
                + " VALUES ('user-1', 1, 0, 0)");
        db.execSQL("INSERT INTO muscle (id, code, name, sort_order) VALUES ('m-1', 'chest', 'Peito', 0)");
        db.execSQL("INSERT INTO exercise (id, name, search_text, tracking_type, load_basis, implement_count,"
                + " laterality, is_active, created_at, updated_at, sync_status)"
                + " VALUES ('ex-1', 'Supino', 'supino', 'WEIGHT_REPS', 'TOTAL', 1, 'BILATERAL', 1, 0, 0, 'SYNCED')");
        db.execSQL("INSERT INTO workout_template (id, owner_user_id, name, sort_order, origin,"
                + " created_at, updated_at, sync_status)"
                + " VALUES ('" + TEMPLATE_ID + "', 'user-1', 'Push A', 0, 'CREATED', 0, 0, 'PENDING')");
        db.execSQL("INSERT INTO template_exercise (id, template_id, exercise_id, position, rest_seconds, side_mode)"
                + " VALUES ('te-1', '" + TEMPLATE_ID + "', 'ex-1', 0, 90, 'COMBINED')");
        db.execSQL("INSERT INTO template_set (id, template_exercise_id, position, target_reps_min,"
                + " target_reps_max) VALUES ('" + SET_ID + "', 'te-1', 0, 12, 12)");
    }

    private static void seedV2TechniqueAndSettings(SQLiteDatabase db) {
        db.execSQL("INSERT INTO training_technique (id, code, name, scope, counts_as_working_set,"
                + " sort_order, is_active, created_at, updated_at)"
                + " VALUES ('t-warmup', 'AQ', 'Aquecimento', 'SET', 0, 0, 1, 0, 0)");
        db.execSQL("UPDATE template_set SET technique_id = 't-warmup' WHERE id = '" + SET_ID + "'");
        db.execSQL("INSERT INTO user_setting (owner_user_id, setting_key, value, updated_at, sync_status)"
                + " VALUES ('user-1', '" + UserSettingEntity.KEY_REST_DEFAULT_SECONDS + "', '120', 0, 'PENDING')");
    }

    private static void seedV3SessionHierarchy(
            SQLiteDatabase db, String sessionId, String sessionExerciseId, String setLogId,
            String localDate, String routineId, String routineDate) {
        String routineIdSql = routineId == null ? "NULL" : "'" + routineId + "'";
        String routineDateSql = routineDate == null ? "NULL" : "'" + routineDate + "'";
        if (routineId == null) {
            db.execSQL("INSERT INTO workout_session (id, owner_user_id, template_id, name, status, started_at,"
                    + " time_zone, local_date, total_paused_ms, created_at, updated_at, sync_status)"
                    + " VALUES ('" + sessionId + "', 'user-1', '" + TEMPLATE_ID + "', 'Push A', 'COMPLETED', 1000,"
                    + " 'America/Sao_Paulo', '" + localDate + "', 0, 1000, 2000, 'PENDING')");
        } else {
            db.execSQL("INSERT INTO workout_session (id, owner_user_id, template_id, routine_id, routine_date,"
                    + " name, status, started_at, time_zone, local_date, total_paused_ms,"
                    + " created_at, updated_at, sync_status)"
                    + " VALUES ('" + sessionId + "', 'user-1', '" + TEMPLATE_ID + "', " + routineIdSql + ", "
                    + routineDateSql + ", 'Push A', 'COMPLETED', 1000, 'America/Sao_Paulo', '"
                    + localDate + "', 0, 1000, 2000, 'PENDING')");
        }
        db.execSQL("INSERT INTO session_exercise (id, session_id, exercise_id, position, exercise_name,"
                + " tracking_type, load_basis, implement_count, laterality, side_mode, rest_seconds)"
                + " VALUES ('" + sessionExerciseId + "', '" + sessionId + "', 'ex-1', 0, 'Supino',"
                + " 'WEIGHT_REPS', 'PER_IMPLEMENT', 2, 'BILATERAL', 'COMBINED', 90)");
        db.execSQL("INSERT INTO set_log (id, session_exercise_id, position, planned_rest_seconds, status,"
                + " weight_g, reps, completed_at)"
                + " VALUES ('" + setLogId + "', '" + sessionExerciseId + "', 0, 90, 'COMPLETED',"
                + " 20000, 10, 2000)");
    }

    private static void seedV5BodyMeasurement(SQLiteDatabase db) {
        db.execSQL("INSERT OR IGNORE INTO body_metric_definition (id, code, name, unit, sort_order)"
                + " VALUES ('" + BodyMetricDefinitionEntity.BODY_WEIGHT_ID + "', '"
                + BodyMetricDefinitionEntity.CODE_BODY_WEIGHT + "', '"
                + BodyMetricDefinitionEntity.NAME_BODY_WEIGHT + "', '"
                + BodyMetricDefinitionEntity.UNIT_GRAMS + "', 0)");
        db.execSQL("INSERT INTO body_measurement (id, owner_user_id, measured_at, local_date, source,"
                + " notes, created_at, updated_at, sync_status)"
                + " VALUES ('bm-v5', 'user-1', 1000, '2026-09-21', 'MANUAL', 'Em jejum', 1000, 1000, 'PENDING')");
        db.execSQL("INSERT INTO body_metric_value (id, measurement_id, metric_id, value)"
                + " VALUES ('bmv-v5', 'bm-v5', '" + BodyMetricDefinitionEntity.BODY_WEIGHT_ID + "', 81250.0)");
    }

    private static void seedV6PersonalRecord(
            SQLiteDatabase db, String prId, String sessionId, String setLogId) {
        db.execSQL("INSERT INTO personal_record (id, owner_user_id, exercise_id, record_type, value,"
                + " weight_g, reps, load_basis, session_id, set_log_id, achieved_at, is_baseline)"
                + " VALUES ('" + prId + "', 'user-1', 'ex-1', 'MAX_WEIGHT', 20000, NULL, 10,"
                + " 'PER_IMPLEMENT', '" + sessionId + "', '" + setLogId + "', 2000, 1)");
    }

    private static void seedV7RoutineGoalAndSession(SQLiteDatabase db) {
        db.execSQL("INSERT INTO routine (id, owner_user_id, name, kind, anchor_date, is_active,"
                + " reminder_enabled, reminder_time, reminder_lead_minutes, created_at, updated_at, sync_status)"
                + " VALUES ('r-v7', 'user-1', 'Upper / Lower', 'CYCLE', '2026-09-21', 1, 1, '07:30', 15, 100, 100, 'PENDING')");
        db.execSQL("INSERT INTO routine_slot (id, routine_id, day_index, template_id, label)"
                + " VALUES ('rs-v7', 'r-v7', 0, '" + TEMPLATE_ID + "', 'Upper')");
        seedV3SessionHierarchy(db, "s-v7", "se-v7", "sl-v7", "2026-09-21", "r-v7", "2026-09-21");
        db.execSQL("INSERT INTO routine_adjustment (id, routine_id, kind, effective_date, days,"
                + " template_id, session_id, created_at)"
                + " VALUES ('ra-v7', 'r-v7', 'SUBSTITUTE', '2026-09-21', 0, '" + TEMPLATE_ID + "', 's-v7', 150)");
        db.execSQL("INSERT INTO goal (id, owner_user_id, kind, target, starts_on, ends_on,"
                + " is_active, created_at, updated_at, sync_status)"
                + " VALUES ('g-v7', 'user-1', 'SESSIONS_PER_WEEK', 4, '2026-09-21', NULL, 1, 100, 100, 'PENDING')");
    }

    private int count(String sql) {
        try (Cursor cursor = database.getOpenHelper().getReadableDatabase().query(sql)) {
            assertTrue(cursor.moveToFirst());
            return cursor.getInt(0);
        }
    }
}
