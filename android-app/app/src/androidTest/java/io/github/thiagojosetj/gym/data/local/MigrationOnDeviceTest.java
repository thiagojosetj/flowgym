package io.github.thiagojosetj.gym.data.local;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.database.Cursor;

import androidx.room.testing.MigrationTestHelper;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.IOException;

import io.github.thiagojosetj.gym.data.local.entity.BodyMetricDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserSettingEntity;

/**
 * The same migration the JVM test covers, but on the device's real SQLite, with Room's own
 * {@link MigrationTestHelper} (which cannot run under Robolectric on Windows — ADR-0012).
 * Every step {@code v1..v8 → v9} seeds representative user data and asserts it survives migration.
 *
 * <p>Run with: {@code ./gradlew :app:connectedDebugAndroidTest}
 */
@RunWith(AndroidJUnit4.class)
public class MigrationOnDeviceTest {

    private static final String DB_NAME = "migration-device-test.db";
    private static final String TEMPLATE_ID = "tpl-1";
    private static final String SET_ID = "set-1";

    @Rule
    public MigrationTestHelper helper = new MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(), AppDatabase.class);

    @Test
    public void migratesFromVersion1KeepingThePlannedSets() throws IOException {
        SupportSQLiteDatabase db = helper.createDatabase(DB_NAME, 1);
        seedBaseUserAndTemplate(db);
        db.close();

        // Validates every table, column, index and foreign key against the exported schema.
        SupportSQLiteDatabase migrated = helper.runMigrationsAndValidate(DB_NAME, 9, true,
                AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5, AppDatabase.MIGRATION_5_6, AppDatabase.MIGRATION_6_7,
                AppDatabase.MIGRATION_7_8, AppDatabase.MIGRATION_8_9);

        try (Cursor cursor = migrated.query(
                "SELECT target_reps_min, technique_id FROM template_set WHERE id = '" + SET_ID + "'")) {
            assertTrue("the planned set must survive the migration", cursor.moveToFirst());
            assertEquals(12, cursor.getInt(0));
            assertTrue("a migrated set has no technique yet", cursor.isNull(1));
        }
        migrated.close();
    }

    @Test
    public void migratesFromVersion2CreatingTheSessionTables() throws IOException {
        String name = "migration-device-test-2.db";
        SupportSQLiteDatabase db = helper.createDatabase(name, 2);
        seedBaseUserAndTemplate(db);
        seedV2TechniqueAndSettings(db);
        db.close();

        SupportSQLiteDatabase migrated =
                helper.runMigrationsAndValidate(name, 9, true, AppDatabase.MIGRATION_2_3,
                        AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5,
                        AppDatabase.MIGRATION_5_6, AppDatabase.MIGRATION_6_7,
                        AppDatabase.MIGRATION_7_8, AppDatabase.MIGRATION_8_9);

        try (Cursor cursor = migrated.query("SELECT COUNT(*) FROM workout_session")) {
            assertTrue(cursor.moveToFirst());
            assertEquals(0, cursor.getInt(0));
        }
        try (Cursor cursor = migrated.query(
                "SELECT code, counts_as_working_set FROM training_technique WHERE id = 't-warmup'")) {
            assertTrue(cursor.moveToFirst());
            assertEquals("AQ", cursor.getString(0));
            assertEquals(0, cursor.getInt(1));
        }
        try (Cursor cursor = migrated.query(
                "SELECT value FROM user_setting WHERE owner_user_id = 'user-1' AND setting_key = '"
                        + UserSettingEntity.KEY_REST_DEFAULT_SECONDS + "'")) {
            assertTrue(cursor.moveToFirst());
            assertEquals("120", cursor.getString(0));
        }
        migrated.close();
    }

    @Test
    public void migratesFromVersion3PreservingSessionsAndSetLogs() throws IOException {
        String name = "migration-device-test-3.db";
        SupportSQLiteDatabase db = helper.createDatabase(name, 3);
        seedBaseUserAndTemplate(db);
        seedV2TechniqueAndSettings(db);
        seedV3SessionHierarchy(db, "s-v3", "se-v3", "sl-v3", "2026-09-20", null, null);
        db.execSQL("INSERT INTO session_pause (id, session_id, started_at, ended_at)"
                + " VALUES ('p-v3', 's-v3', 1500, 1800)");
        db.execSQL("INSERT INTO set_log (id, session_exercise_id, parent_set_id, position,"
                + " planned_rest_seconds, weight_g, reps, status, completed_at)"
                + " VALUES ('sl-v3-drop', 'se-v3', 'sl-v3', 1, 0, 60000, 8, 'COMPLETED', 2100)");
        db.close();

        SupportSQLiteDatabase migrated =
                helper.runMigrationsAndValidate(name, 9, true, AppDatabase.MIGRATION_3_4,
                        AppDatabase.MIGRATION_4_5, AppDatabase.MIGRATION_5_6,
                        AppDatabase.MIGRATION_6_7, AppDatabase.MIGRATION_7_8,
                        AppDatabase.MIGRATION_8_9);

        try (Cursor cursor = migrated.query(
                "SELECT name, local_date FROM workout_session WHERE id = 's-v3'")) {
            assertTrue(cursor.moveToFirst());
            assertEquals("Push A", cursor.getString(0));
            assertEquals("2026-09-20", cursor.getString(1));
        }
        try (Cursor cursor = migrated.query(
                "SELECT started_at, ended_at FROM session_pause WHERE id = 'p-v3'")) {
            assertTrue(cursor.moveToFirst());
            assertEquals(1500L, cursor.getLong(0));
            assertEquals(1800L, cursor.getLong(1));
        }
        try (Cursor cursor = migrated.query(
                "SELECT parent_set_id, weight_g, reps FROM set_log WHERE id = 'sl-v3-drop'")) {
            assertTrue(cursor.moveToFirst());
            assertEquals("sl-v3", cursor.getString(0));
            assertEquals(60000L, cursor.getLong(1));
            assertEquals(8, cursor.getInt(2));
        }
        migrated.close();
    }

    @Test
    public void migratesFromVersion4CreatingBodyMeasurementTables() throws IOException {
        String name = "migration-device-test-4.db";
        SupportSQLiteDatabase db = helper.createDatabase(name, 4);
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
        db.close();

        SupportSQLiteDatabase migrated =
                helper.runMigrationsAndValidate(name, 9, true, AppDatabase.MIGRATION_4_5,
                        AppDatabase.MIGRATION_5_6, AppDatabase.MIGRATION_6_7,
                        AppDatabase.MIGRATION_7_8, AppDatabase.MIGRATION_8_9);

        try (Cursor cursor = migrated.query("SELECT group_id FROM template_exercise WHERE id = 'te-1'")) {
            assertTrue(cursor.moveToFirst());
            assertEquals("teg-1", cursor.getString(0));
        }
        try (Cursor cursor = migrated.query("SELECT group_id FROM session_exercise WHERE id = 'se-v4'")) {
            assertTrue(cursor.moveToFirst());
            assertEquals("seg-1", cursor.getString(0));
        }
        try (Cursor cursor = migrated.query(
                "SELECT code, unit FROM body_metric_definition WHERE code = 'body_weight'")) {
            assertTrue("body_weight definition must be seeded", cursor.moveToFirst());
            assertEquals("body_weight", cursor.getString(0));
            assertEquals("g", cursor.getString(1));
        }
        migrated.close();
    }

    @Test
    public void migratesFromVersion5CreatingPersonalRecordTable() throws IOException {
        String name = "migration-device-test-5.db";
        SupportSQLiteDatabase db = helper.createDatabase(name, 5);
        seedBaseUserAndTemplate(db);
        seedV2TechniqueAndSettings(db);
        seedV3SessionHierarchy(db, "s-v5", "se-v5", "sl-v5", "2026-09-21", null, null);
        seedV5BodyMeasurement(db);
        db.close();

        SupportSQLiteDatabase migrated =
                helper.runMigrationsAndValidate(name, 9, true, AppDatabase.MIGRATION_5_6,
                        AppDatabase.MIGRATION_6_7, AppDatabase.MIGRATION_7_8,
                        AppDatabase.MIGRATION_8_9);

        try (Cursor cursor = migrated.query(
                "SELECT local_date, notes FROM body_measurement WHERE id = 'bm-v5'")) {
            assertTrue(cursor.moveToFirst());
            assertEquals("2026-09-21", cursor.getString(0));
            assertEquals("Em jejum", cursor.getString(1));
        }
        try (Cursor cursor = migrated.query(
                "SELECT metric_id, value FROM body_metric_value WHERE id = 'bmv-v5'")) {
            assertTrue(cursor.moveToFirst());
            assertEquals(BodyMetricDefinitionEntity.BODY_WEIGHT_ID, cursor.getString(0));
            assertEquals(81250.0, cursor.getDouble(1), 0.001);
        }
        try (Cursor cursor = migrated.query("SELECT COUNT(*) FROM personal_record")) {
            assertTrue(cursor.moveToFirst());
            assertEquals(0, cursor.getInt(0));
        }
        migrated.close();
    }

    @Test
    public void migratesFromVersion6CreatingRoutineAndGoalTables() throws IOException {
        String name = "migration-device-test-6.db";
        SupportSQLiteDatabase db = helper.createDatabase(name, 6);
        seedBaseUserAndTemplate(db);
        seedV2TechniqueAndSettings(db);
        seedV3SessionHierarchy(db, "s-v6", "se-v6", "sl-v6", "2026-09-21", null, null);
        seedV5BodyMeasurement(db);
        seedV6PersonalRecord(db, "pr-v6", "s-v6", "sl-v6");
        db.close();

        SupportSQLiteDatabase migrated =
                helper.runMigrationsAndValidate(name, 9, true, AppDatabase.MIGRATION_6_7,
                        AppDatabase.MIGRATION_7_8, AppDatabase.MIGRATION_8_9);

        try (Cursor cursor = migrated.query(
                "SELECT value, load_basis, is_baseline, sync_status FROM personal_record WHERE id = 'pr-v6'")) {
            assertTrue(cursor.moveToFirst());
            assertEquals(20000L, cursor.getLong(0));
            assertEquals("PER_IMPLEMENT", cursor.getString(1));
            assertEquals(1, cursor.getInt(2));
            assertEquals("PENDING", cursor.getString(3));
        }
        try (Cursor cursor = migrated.query("SELECT COUNT(*) FROM routine")) {
            assertTrue(cursor.moveToFirst());
            assertEquals(0, cursor.getInt(0));
        }
        try (Cursor cursor = migrated.query("SELECT COUNT(*) FROM goal")) {
            assertTrue(cursor.moveToFirst());
            assertEquals(0, cursor.getInt(0));
        }
        migrated.close();
    }

    @Test
    public void migratesFromVersion7CreatingAchievementsAndExerciseTechnique() throws IOException {
        String name = "migration-device-test-7.db";
        SupportSQLiteDatabase db = helper.createDatabase(name, 7);
        seedBaseUserAndTemplate(db);
        seedV2TechniqueAndSettings(db);
        seedV7RoutineGoalAndSession(db);
        seedV5BodyMeasurement(db);
        seedV6PersonalRecord(db, "pr-v7", "s-v7", "sl-v7");
        db.close();

        SupportSQLiteDatabase migrated =
                helper.runMigrationsAndValidate(name, 9, true, AppDatabase.MIGRATION_7_8,
                        AppDatabase.MIGRATION_8_9);

        try (Cursor cursor = migrated.query(
                "SELECT name, kind, is_active, reminder_time FROM routine WHERE id = 'r-v7'")) {
            assertTrue(cursor.moveToFirst());
            assertEquals("Upper / Lower", cursor.getString(0));
            assertEquals("CYCLE", cursor.getString(1));
            assertEquals(1, cursor.getInt(2));
            assertEquals("07:30", cursor.getString(3));
        }
        try (Cursor cursor = migrated.query(
                "SELECT kind, effective_date, session_id, sync_status FROM routine_adjustment WHERE id = 'ra-v7'")) {
            assertTrue(cursor.moveToFirst());
            assertEquals("SUBSTITUTE", cursor.getString(0));
            assertEquals("2026-09-21", cursor.getString(1));
            assertEquals("s-v7", cursor.getString(2));
            assertEquals("PENDING", cursor.getString(3));
        }
        try (Cursor cursor = migrated.query("SELECT kind, target FROM goal WHERE id = 'g-v7'")) {
            assertTrue(cursor.moveToFirst());
            assertEquals("SESSIONS_PER_WEEK", cursor.getString(0));
            assertEquals(4, cursor.getInt(1));
        }
        try (Cursor cursor = migrated.query("SELECT COUNT(*) FROM user_achievement")) {
            assertTrue(cursor.moveToFirst());
            assertEquals(0, cursor.getInt(0));
        }
        migrated.close();
    }

    @Test
    public void migratesFromVersion8CreatingSyncTables() throws IOException {
        String name = "migration-device-test-8.db";
        SupportSQLiteDatabase db = helper.createDatabase(name, 8);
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
        db.close();

        SupportSQLiteDatabase migrated =
                helper.runMigrationsAndValidate(name, 9, true, AppDatabase.MIGRATION_8_9);

        try (Cursor cursor = migrated.query(
                "SELECT tier_id, unlocked_at, session_id, sync_status FROM user_achievement WHERE id = 'ua-v8'")) {
            assertTrue(cursor.moveToFirst());
            assertEquals("at-v8", cursor.getString(0));
            assertEquals(2500L, cursor.getLong(1));
            assertEquals("s-v7", cursor.getString(2));
            assertEquals("PENDING", cursor.getString(3));
        }
        try (Cursor cursor = migrated.query("SELECT sync_status FROM routine_adjustment WHERE id = 'ra-v7'")) {
            assertTrue(cursor.moveToFirst());
            assertEquals("PENDING", cursor.getString(0));
        }
        try (Cursor cursor = migrated.query("SELECT COUNT(*) FROM sync_state")) {
            assertTrue(cursor.moveToFirst());
            assertEquals(0, cursor.getInt(0));
        }
        try (Cursor cursor = migrated.query("SELECT COUNT(*) FROM sync_conflict")) {
            assertTrue(cursor.moveToFirst());
            assertEquals(0, cursor.getInt(0));
        }
        migrated.close();
    }

    private static void seedBaseUserAndTemplate(SupportSQLiteDatabase db) {
        db.execSQL("INSERT INTO app_metadata (meta_key, meta_value) VALUES ('current_user_id', 'user-1')");
        db.execSQL("INSERT INTO user_profile (id, is_local, created_at, updated_at) VALUES ('user-1', 1, 0, 0)");
        db.execSQL("INSERT INTO exercise (id, name, search_text, tracking_type, load_basis, implement_count,"
                + " laterality, is_active, created_at, updated_at, sync_status)"
                + " VALUES ('ex-1', 'Supino', 'supino', 'WEIGHT_REPS', 'TOTAL', 1, 'BILATERAL', 1, 0, 0, 'SYNCED')");
        db.execSQL("INSERT INTO workout_template (id, owner_user_id, name, sort_order, origin,"
                + " created_at, updated_at, sync_status)"
                + " VALUES ('" + TEMPLATE_ID + "', 'user-1', 'Push A', 0, 'CREATED', 0, 0, 'PENDING')");
        db.execSQL("INSERT INTO template_exercise (id, template_id, exercise_id, position, rest_seconds, side_mode)"
                + " VALUES ('te-1', '" + TEMPLATE_ID + "', 'ex-1', 0, 90, 'COMBINED')");
        db.execSQL("INSERT INTO template_set (id, template_exercise_id, position, target_reps_min, target_reps_max)"
                + " VALUES ('" + SET_ID + "', 'te-1', 0, 12, 12)");
    }

    private static void seedV2TechniqueAndSettings(SupportSQLiteDatabase db) {
        db.execSQL("INSERT INTO training_technique (id, code, name, scope, counts_as_working_set,"
                + " sort_order, is_active, created_at, updated_at)"
                + " VALUES ('t-warmup', 'AQ', 'Aquecimento', 'SET', 0, 0, 1, 0, 0)");
        db.execSQL("UPDATE template_set SET technique_id = 't-warmup' WHERE id = '" + SET_ID + "'");
        db.execSQL("INSERT INTO user_setting (owner_user_id, setting_key, value, updated_at, sync_status)"
                + " VALUES ('user-1', '" + UserSettingEntity.KEY_REST_DEFAULT_SECONDS + "', '120', 0, 'PENDING')");
    }

    private static void seedV3SessionHierarchy(
            SupportSQLiteDatabase db, String sessionId, String sessionExerciseId, String setLogId,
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

    private static void seedV5BodyMeasurement(SupportSQLiteDatabase db) {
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
            SupportSQLiteDatabase db, String prId, String sessionId, String setLogId) {
        db.execSQL("INSERT INTO personal_record (id, owner_user_id, exercise_id, record_type, value,"
                + " weight_g, reps, load_basis, session_id, set_log_id, achieved_at, is_baseline)"
                + " VALUES ('" + prId + "', 'user-1', 'ex-1', 'MAX_WEIGHT', 20000, NULL, 10,"
                + " 'PER_IMPLEMENT', '" + sessionId + "', '" + setLogId + "', 2000, 1)");
    }

    private static void seedV7RoutineGoalAndSession(SupportSQLiteDatabase db) {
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
}
