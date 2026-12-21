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

/**
 * The same migration the JVM test covers, but on the device's real SQLite, with Room's own
 * {@link MigrationTestHelper} (which cannot run under Robolectric on Windows — ADR-0012).
 *
 * <p>Run with: {@code ./gradlew :app:connectedDebugAndroidTest}
 */
@RunWith(AndroidJUnit4.class)
public class MigrationOnDeviceTest {

    private static final String DB_NAME = "migration-device-test.db";
    private static final String SET_ID = "set-1";

    @Rule
    public MigrationTestHelper helper = new MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(), AppDatabase.class);

    @Test
    public void migratesFromVersion1KeepingThePlannedSets() throws IOException {
        SupportSQLiteDatabase db = helper.createDatabase(DB_NAME, 1);
        db.execSQL("INSERT INTO app_metadata (meta_key, meta_value) VALUES ('current_user_id', 'user-1')");
        db.execSQL("INSERT INTO user_profile (id, is_local, created_at, updated_at) VALUES ('user-1', 1, 0, 0)");
        db.execSQL("INSERT INTO exercise (id, name, search_text, tracking_type, load_basis, implement_count,"
                + " laterality, is_active, created_at, updated_at, sync_status)"
                + " VALUES ('ex-1', 'Supino', 'supino', 'WEIGHT_REPS', 'TOTAL', 1, 'BILATERAL', 1, 0, 0, 'SYNCED')");
        db.execSQL("INSERT INTO workout_template (id, owner_user_id, name, sort_order, origin,"
                + " created_at, updated_at, sync_status)"
                + " VALUES ('tpl-1', 'user-1', 'Push A', 0, 'CREATED', 0, 0, 'PENDING')");
        db.execSQL("INSERT INTO template_exercise (id, template_id, exercise_id, position, rest_seconds, side_mode)"
                + " VALUES ('te-1', 'tpl-1', 'ex-1', 0, 90, 'COMBINED')");
        db.execSQL("INSERT INTO template_set (id, template_exercise_id, position, target_reps_min, target_reps_max)"
                + " VALUES ('" + SET_ID + "', 'te-1', 0, 12, 12)");
        db.close();

        // Validates every table, column, index and foreign key against the exported schema.
        SupportSQLiteDatabase migrated = helper.runMigrationsAndValidate(DB_NAME, AppDatabase.VERSION, true,
                AppDatabase.migrations());

        try (Cursor cursor = migrated.query(
                "SELECT target_reps_min, technique_id FROM template_set WHERE id = '" + SET_ID + "'")) {
            assertTrue("the planned set must survive the migration", cursor.moveToFirst());
            assertEquals(12, cursor.getInt(0));
            assertTrue("a migrated set has no technique yet", cursor.isNull(1));
        }
        migrated.close();
    }

    @Test
    public void migratesVersion4KeepingExistingSessions() throws IOException {
        String name = "migration-device-test-4.db";
        SupportSQLiteDatabase db = helper.createDatabase(name, 4);
        db.execSQL("INSERT INTO user_profile (id, is_local, created_at, updated_at) VALUES ('user-1', 1, 0, 0)");
        db.execSQL("INSERT INTO workout_session (id, owner_user_id, name, status, started_at,"
                + " time_zone, local_date, total_paused_ms, created_at, updated_at, sync_status)"
                + " VALUES ('s-4', 'user-1', 'Push A', 'COMPLETED', 10, 'UTC', '2026-09-25', 0, 10, 20, 'PENDING')");
        db.close();
        SupportSQLiteDatabase migrated = helper.runMigrationsAndValidate(name, AppDatabase.VERSION, true, AppDatabase.migrations());
        try (Cursor cursor = migrated.query("SELECT name FROM workout_session WHERE id = 's-4'")) {
            assertTrue(cursor.moveToFirst());
            assertEquals("Push A", cursor.getString(0));
        }
        try (Cursor cursor = migrated.query("SELECT unit FROM body_metric_definition WHERE code = 'WEIGHT'")) {
            assertTrue(cursor.moveToFirst());
            assertEquals("g", cursor.getString(0));
        }
        migrated.close();
    }

    @Test
    public void migratesVersion5KeepingBodyWeights() throws IOException {
        String name = "migration-device-test-5.db";
        SupportSQLiteDatabase db = helper.createDatabase(name, 5);
        db.execSQL("INSERT INTO body_metric_definition (id, code, name, unit, sort_order)"
                + " VALUES ('weight', 'WEIGHT', 'Peso corporal', 'g', 0)");
        db.execSQL("INSERT INTO body_measurement (id, owner_user_id, measured_at, local_date,"
                + " offset_seconds, source, created_at, updated_at, sync_status)"
                + " VALUES ('m-1', 'user-1', 10, '2026-09-25', -10800, 'MANUAL', 10, 10, 'PENDING')");
        db.execSQL("INSERT INTO body_metric_value (id, measurement_id, metric_id, value)"
                + " VALUES ('v-1', 'm-1', 'weight', 72345)");
        db.close();
        SupportSQLiteDatabase migrated = helper.runMigrationsAndValidate(name, AppDatabase.VERSION, true,
                AppDatabase.migrations());
        try (Cursor cursor = migrated.query("SELECT value FROM body_metric_value WHERE id = 'v-1'")) {
            assertTrue(cursor.moveToFirst());
            assertEquals(72345, cursor.getInt(0));
        }
        migrated.close();
    }

    @Test
    public void migratesVersion6PreservingRoutines() throws IOException {
        String name = "migration-device-test-6.db";
        SupportSQLiteDatabase db = helper.createDatabase(name, 6);
        db.execSQL("INSERT INTO routine (id, owner_user_id, name, kind, anchor_date, is_active,"
                + " reminder_enabled, reminder_time, reminder_lead_minutes, created_at, updated_at, sync_status)"
                + " VALUES ('r-1', 'user-1', 'Cycle', 'CYCLE', '2026-09-21', 1, 0, '18:00', 0, 0, 0, 'PENDING')");
        db.close();
        SupportSQLiteDatabase migrated = helper.runMigrationsAndValidate(name, AppDatabase.VERSION, true,
                AppDatabase.migrations());
        try (Cursor cursor = migrated.query("SELECT name FROM routine WHERE id = 'r-1'")) {
            assertTrue(cursor.moveToFirst());
            assertEquals("Cycle", cursor.getString(0));
        }
        migrated.close();
    }

    @Test
    public void migratesVersion7PreservingExercises() throws IOException {
        String name = "migration-device-test-7.db";
        SupportSQLiteDatabase db = helper.createDatabase(name, 7);
        db.execSQL("INSERT INTO workout_template (id, owner_user_id, name, sort_order, origin,"
                + " created_at, updated_at, sync_status) VALUES ('tpl', 'user', 'Push', 0, 'CREATED', 0, 0, 'PENDING')");
        db.execSQL("INSERT INTO exercise (id, name, search_text, tracking_type, load_basis, implement_count,"
                + " laterality, is_active, created_at, updated_at, sync_status)"
                + " VALUES ('ex', 'Supino', 'supino', 'WEIGHT_REPS', 'TOTAL', 1, 'BILATERAL', 1, 0, 0, 'SYNCED')");
        db.execSQL("INSERT INTO template_exercise (id, template_id, exercise_id, position, rest_seconds, side_mode)"
                + " VALUES ('te', 'tpl', 'ex', 0, 90, 'COMBINED')");
        db.close();
        SupportSQLiteDatabase migrated = helper.runMigrationsAndValidate(name, AppDatabase.VERSION, true,
                AppDatabase.migrations());
        try (Cursor cursor = migrated.query("SELECT technique_id FROM template_exercise WHERE id = 'te'")) {
            assertTrue(cursor.moveToFirst());
            assertTrue(cursor.isNull(0));
        }
        migrated.close();
    }

    @Test
    public void migratesFromVersion2CreatingTheSessionTables() throws IOException {
        String name = "migration-device-test-2.db";
        SupportSQLiteDatabase db = helper.createDatabase(name, 2);
        db.execSQL("INSERT INTO app_metadata (meta_key, meta_value) VALUES ('current_user_id', 'user-1')");
        db.execSQL("INSERT INTO user_profile (id, is_local, created_at, updated_at) VALUES ('user-1', 1, 0, 0)");
        db.close();

        SupportSQLiteDatabase migrated =
                helper.runMigrationsAndValidate(name, AppDatabase.VERSION, true, AppDatabase.migrations());

        // The session tables exist and the rows that were there are untouched.
        try (Cursor cursor = migrated.query("SELECT COUNT(*) FROM workout_session")) {
            assertTrue(cursor.moveToFirst());
            assertEquals(0, cursor.getInt(0));
        }
        try (Cursor cursor = migrated.query("SELECT COUNT(*) FROM user_profile")) {
            assertTrue(cursor.moveToFirst());
            assertEquals(1, cursor.getInt(0));
        }
        migrated.close();
    }
}
