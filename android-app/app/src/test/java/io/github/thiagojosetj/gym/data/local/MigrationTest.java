package io.github.thiagojosetj.gym.data.local;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.room.Room;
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

import io.github.thiagojosetj.gym.data.local.entity.TrainingTechniqueEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserSettingEntity;

/**
 * Real migration coverage on the JVM: builds a version 1 database from the exported schema, puts a
 * template in it, then opens it with Room. Room runs every migration in turn and validates the
 * result against the current schema, so a wrong statement fails here.
 *
 * <p>Room's own MigrationTestHelper would be the usual tool, but it cannot run under Robolectric on
 * Windows (ADR-0012), and this test does the same job without it.
 */
@RunWith(AndroidJUnit4.class)
public class MigrationTest {

    private static final String DB_NAME = "migration-test.db";
    private static final String TEMPLATE_ID = "tpl-1";
    private static final String SET_ID = "set-1";

    private AppDatabase database;

    @After
    public void tearDown() {
        if (database != null) {
            database.close();
        }
        Context context = ApplicationProvider.getApplicationContext();
        context.getDatabasePath(DB_NAME).delete();
    }

    @Test
    public void migratesFromVersion1KeepingTemplatesAndAddingTechniquesAndSettings() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        File file = context.getDatabasePath(DB_NAME);
        createVersionDatabase(file, 1);

        database = Room.databaseBuilder(context, AppDatabase.class, DB_NAME)
                .addMigrations(AppDatabase.migrations())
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

        assertEquals(1, count("SELECT COUNT(*) FROM body_metric_definition WHERE code = 'WEIGHT' AND unit = 'g'"));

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
    }

    @Test
    public void migratesVersion2PreservingTemplatesWithoutInventingSessions() throws Exception {
        // v2 had no session tables at all. A template from it must arrive whole, and the workout
        // tables that did not exist yet must arrive empty: a migration that filled them in would be
        // claiming workouts the person never performed.
        Context context = ApplicationProvider.getApplicationContext();
        createVersionDatabase(context.getDatabasePath(DB_NAME), 2);

        database = Room.databaseBuilder(context, AppDatabase.class, DB_NAME)
                .addMigrations(AppDatabase.migrations()).allowMainThreadQueries().build();

        assertEquals(1, count("SELECT COUNT(*) FROM workout_template WHERE id = '" + TEMPLATE_ID + "'"));
        assertEquals(1, count("SELECT COUNT(*) FROM template_set WHERE id = '" + SET_ID + "'"));
        assertEquals(0, count("SELECT COUNT(*) FROM workout_session"));
        assertEquals(0, count("SELECT COUNT(*) FROM set_log"));
    }

    @Test
    public void migratesVersion3PreservingARecordedWorkoutWithoutInventingAnything() throws Exception {
        // The one that matters most: a workout recorded at v3 crosses five migrations to reach the
        // current version, including the one that added the technique snapshot to session_exercise
        // and the one that added routines. History is immutable (ADR-0041), so the numbers must
        // arrive exactly as they were performed, and the columns that did not exist then must
        // arrive null - a workout from before routines existed belonged to no routine, and saying
        // it did would be inventing a fact nobody recorded.
        Context context = ApplicationProvider.getApplicationContext();
        File file = context.getDatabasePath(DB_NAME);
        createVersionDatabase(file, 3);
        SQLiteDatabase old = SQLiteDatabase.openDatabase(file.getPath(), null, SQLiteDatabase.OPEN_READWRITE);
        try {
            old.execSQL("INSERT INTO workout_session (id, owner_user_id, template_id, name, status,"
                    + " started_at, ended_at, time_zone, local_date, total_paused_ms, created_at,"
                    + " updated_at, sync_status) VALUES ('s-3', 'user-1', '" + TEMPLATE_ID + "',"
                    + " 'Push A', 'COMPLETED', 10, 3610, 'America/Sao_Paulo', '2026-09-25', 0, 10,"
                    + " 20, 'PENDING')");
            old.execSQL("INSERT INTO session_exercise (id, session_id, exercise_id,"
                    + " template_exercise_id, position, exercise_name, tracking_type, load_basis,"
                    + " implement_count, laterality, side_mode, rest_seconds)"
                    + " VALUES ('se-3', 's-3', 'ex-1', 'te-1', 0, 'Supino', 'WEIGHT_REPS', 'TOTAL',"
                    + " 1, 'BILATERAL', 'COMBINED', 90)");
            old.execSQL("INSERT INTO set_log (id, session_exercise_id, position,"
                    + " planned_rest_seconds, weight_g, reps, status, completed_at)"
                    + " VALUES ('sl-3', 'se-3', 0, 90, 60500, 8, 'COMPLETED', 3600)");
        } finally {
            old.close();
        }

        database = Room.databaseBuilder(context, AppDatabase.class, DB_NAME)
                .addMigrations(AppDatabase.migrations()).allowMainThreadQueries().build();

        // What was performed, exactly as performed.
        assertEquals(1, count("SELECT COUNT(*) FROM set_log WHERE id = 'sl-3'"
                + " AND weight_g = 60500 AND reps = 8 AND status = 'COMPLETED'"
                + " AND completed_at = 3600"));
        assertEquals(1, count("SELECT COUNT(*) FROM session_exercise WHERE id = 'se-3'"
                + " AND exercise_name = 'Supino' AND session_id = 's-3'"));
        assertEquals(1, count("SELECT COUNT(*) FROM workout_session WHERE id = 's-3'"
                + " AND status = 'COMPLETED' AND ended_at = 3610"
                + " AND time_zone = 'America/Sao_Paulo' AND local_date = '2026-09-25'"));

        // What did not exist yet stays empty. Each of these columns arrived in a later version.
        assertEquals(1, count("SELECT COUNT(*) FROM session_exercise WHERE id = 'se-3'"
                + " AND group_id IS NULL AND exercise_technique_id IS NULL"
                + " AND exercise_technique_code IS NULL AND exercise_technique_name IS NULL"));
        assertEquals(1, count("SELECT COUNT(*) FROM workout_session WHERE id = 's-3'"
                + " AND routine_id IS NULL AND routine_date IS NULL"));
    }

    @Test
    public void migratesVersion4PreservingExistingSessions() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        File file = context.getDatabasePath(DB_NAME);
        createVersionDatabase(file, 4);
        SQLiteDatabase old = SQLiteDatabase.openDatabase(file.getPath(), null, SQLiteDatabase.OPEN_READWRITE);
        try {
            old.execSQL("INSERT INTO workout_session (id, owner_user_id, template_id, name, status, started_at,"
                    + " time_zone, local_date, total_paused_ms, created_at, updated_at, sync_status)"
                    + " VALUES ('s-4', 'user-1', 'tpl-1', 'Push A', 'COMPLETED', 10,"
                    + " 'UTC', '2026-09-25', 0, 10, 20, 'PENDING')");
        } finally {
            old.close();
        }
        database = Room.databaseBuilder(context, AppDatabase.class, DB_NAME)
                .addMigrations(AppDatabase.migrations()).allowMainThreadQueries().build();
        assertEquals(1, count("SELECT COUNT(*) FROM workout_session WHERE id = 's-4'"));
        assertEquals(1, count("SELECT COUNT(*) FROM template_set WHERE id = '" + SET_ID + "'"));
        assertEquals(1, count("SELECT COUNT(*) FROM body_metric_definition WHERE code = 'WEIGHT'"));
    }

    @Test
    public void migratesVersion5PreservingBodyMeasurements() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        File file = context.getDatabasePath(DB_NAME);
        createVersionDatabase(file, 5);
        SQLiteDatabase old = SQLiteDatabase.openDatabase(file.getPath(), null, SQLiteDatabase.OPEN_READWRITE);
        try {
            old.execSQL("INSERT INTO body_metric_definition (id, code, name, unit, sort_order)"
                    + " VALUES ('weight', 'WEIGHT', 'Peso corporal', 'g', 0)");
            old.execSQL("INSERT INTO body_measurement (id, owner_user_id, measured_at, local_date,"
                    + " offset_seconds, source, created_at, updated_at, sync_status)"
                    + " VALUES ('m-1', 'user-1', 10, '2026-09-25', -10800, 'MANUAL', 10, 10, 'PENDING')");
            old.execSQL("INSERT INTO body_metric_value (id, measurement_id, metric_id, value)"
                    + " VALUES ('v-1', 'm-1', 'weight', 72345)");
        } finally {
            old.close();
        }
        database = Room.databaseBuilder(context, AppDatabase.class, DB_NAME)
                .addMigrations(AppDatabase.migrations()).allowMainThreadQueries().build();
        assertEquals(1, count("SELECT COUNT(*) FROM body_measurement WHERE offset_seconds = -10800"));
        assertEquals(1, count("SELECT COUNT(*) FROM body_metric_value WHERE value = 72345"));
        assertEquals(0, count("SELECT COUNT(*) FROM routine"));
    }

    @Test
    public void migratesVersion6PreservingRoutines() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        File file = context.getDatabasePath(DB_NAME);
        createVersionDatabase(file, 6);
        SQLiteDatabase old = SQLiteDatabase.openDatabase(file.getPath(), null, SQLiteDatabase.OPEN_READWRITE);
        try {
            old.execSQL("INSERT INTO routine (id, owner_user_id, name, kind, anchor_date, is_active,"
                    + " reminder_enabled, reminder_time, reminder_lead_minutes, created_at, updated_at, sync_status)"
                    + " VALUES ('r-1', 'user-1', 'Cycle', 'CYCLE', '2026-09-21', 1, 0, '18:00', 0, 0, 0, 'PENDING')");
        } finally {
            old.close();
        }
        database = Room.databaseBuilder(context, AppDatabase.class, DB_NAME)
                .addMigrations(AppDatabase.migrations()).allowMainThreadQueries().build();
        assertEquals(1, count("SELECT COUNT(*) FROM routine WHERE id = 'r-1'"));
        assertEquals(0, count("SELECT COUNT(*) FROM user_achievement"));
        assertEquals(0, count("SELECT COUNT(*) FROM achievement_definition"));
    }

    @Test
    public void migratesVersion7PreservingExercisesWithoutInventingTechniques() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        createVersionDatabase(context.getDatabasePath(DB_NAME), 7);
        database = Room.databaseBuilder(context, AppDatabase.class, DB_NAME)
                .addMigrations(AppDatabase.migrations()).allowMainThreadQueries().build();
        assertEquals(1, count("SELECT COUNT(*) FROM template_exercise WHERE id = 'te-1' AND technique_id IS NULL"));
        assertEquals(1, count("SELECT COUNT(*) FROM template_set WHERE id = '" + SET_ID + "'"));
    }

    /** Creates the requested database exactly as Room would have left it (schema + identity hash). */
    private static void createVersionDatabase(File file, int version) throws Exception {
        File schemaFile = new File("schemas/" + AppDatabase.class.getName() + "/" + version + ".json");
        assertTrue("v1 schema must stay in the repository", schemaFile.exists());
        JSONObject schema = new JSONObject(new String(Files.readAllBytes(schemaFile.toPath()), StandardCharsets.UTF_8))
                .getJSONObject("database");

        file.getParentFile().mkdirs();
        file.delete();
        SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(file, null);
        try {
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
            // Room checks this table on open; without the v1 hash it refuses the database.
            db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)");
            db.execSQL("INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, ?)",
                    new Object[]{schema.getString("identityHash")});

            // A template with one exercise and one planned set, to prove data survives.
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
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
            db.setVersion(version);
            db.close();
        }
    }

    private int count(String sql) {
        try (Cursor cursor = database.getOpenHelper().getReadableDatabase().query(sql)) {
            assertTrue(cursor.moveToFirst());
            return cursor.getInt(0);
        }
    }
}
