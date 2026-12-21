package io.github.thiagojosetj.gym.data.backup;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.testutil.TestContainers;

@RunWith(AndroidJUnit4.class)
public class DatabaseSnapshotTest {
    @Rule public final InstantTaskExecutorRule instant = new InstantTaskExecutorRule();
    private AppDatabase source;
    private AppDatabase destination;
    private AppContainer from;
    private AppContainer to;

    @Before public void setUp() {
        source = TestContainers.inMemoryDatabase();
        destination = TestContainers.inMemoryDatabase();
        from = TestContainers.create(source);
        to = TestContainers.create(destination);
        from.start();
        to.start();
    }

    @After public void close() {
        source.close();
        destination.close();
    }

    private void fail(Throwable failure) { throw new AssertionError(failure); }

    @Test public void replacesOnlySeedDataAndPreservesIdentityAndEveryField() {
        from.bodyWeights.add(Weight.ofGrams(72_345), () -> {}, this::fail);
        SupportSQLiteDatabase sql = source.getOpenHelper().getWritableDatabase();
        String owner = from.users.requireCurrentUserId();
        sql.execSQL("INSERT INTO body_measurement (id, owner_user_id, measured_at, offset_seconds, local_date,"
                + " source, created_at, updated_at, deleted_at, sync_status)"
                + " VALUES ('composition', ?, 100, -10800, '2026-09-21', 'MANUAL_COMPOSITION',"
                + " 100, 200, 200, 'PENDING')", new Object[]{owner});
        sql.execSQL("INSERT INTO body_metric_value (id, measurement_id, metric_id, value)"
                + " VALUES ('value', 'composition', 'body-weight', 80123)");
        sql.execSQL("INSERT INTO workout_template (id, owner_user_id, name, sort_order, origin, created_at, updated_at, sync_status)"
                + " VALUES ('template', ?, 'Push', 0, 'CREATED', 1, 1, 'PENDING')", new Object[]{owner});
        sql.execSQL("INSERT INTO template_exercise (id, template_id, exercise_id, position, rest_seconds, side_mode)"
                + " SELECT 'block', 'template', id, 0, 90, 'COMBINED' FROM exercise"
                + " WHERE tracking_type = 'WEIGHT_REPS' LIMIT 1");
        sql.execSQL("INSERT INTO workout_session (id, owner_user_id, template_id, name, status, started_at,"
                + " ended_at, time_zone, local_date, total_paused_ms, created_at, updated_at, sync_status)"
                + " VALUES ('session', ?, 'template', 'Push', 'COMPLETED', 1, 10, 'UTC',"
                + " '2026-09-21', 0, 1, 10, 'PENDING')", new Object[]{owner});
        sql.execSQL("INSERT INTO session_exercise (id, session_id, exercise_id, position, exercise_name,"
                + " tracking_type, load_basis, implement_count, laterality, side_mode, rest_seconds)"
                + " SELECT 'logged-block', 'session', e.id, 0, e.name, e.tracking_type, e.load_basis,"
                + " e.implement_count, e.laterality, 'COMBINED', 90 FROM exercise e"
                + " JOIN template_exercise t ON t.exercise_id = e.id WHERE t.id = 'block'");
        sql.execSQL("INSERT INTO set_log (id, session_exercise_id, position, planned_rest_seconds, weight_g,"
                + " reps, status, completed_at, notes) VALUES"
                + " ('z-parent', 'logged-block', 0, 90, 40000, 10, 'COMPLETED', 4, 'note')");
        sql.execSQL("INSERT INTO set_log (id, session_exercise_id, parent_set_id, position, planned_rest_seconds,"
                + " weight_g, reps, status, completed_at) VALUES"
                + " ('a-child', 'logged-block', 'z-parent', 0, 0, 20000, 8, 'COMPLETED', 5)");
        sql.execSQL("INSERT INTO routine (id, owner_user_id, name, kind, anchor_date, is_active,"
                + " reminder_enabled, reminder_time, reminder_lead_minutes, created_at, updated_at, sync_status)"
                + " VALUES ('routine', ?, 'Ciclo', 'CYCLE', '2026-09-21', 1, 0, '09:00', 0, 1, 1, 'PENDING')",
                new Object[]{owner});
        sql.execSQL("INSERT INTO routine_slot (id, routine_id, day_index, template_id)"
                + " VALUES ('slot', 'routine', 0, 'template')");
        sql.execSQL("INSERT INTO user_achievement (id, owner_user_id, definition_id, tier_id, unlocked_at,"
                + " session_id, session_date) SELECT 'saved-achievement', ?, definition_id, id, 10,"
                + " 'session', '2026-09-21' FROM achievement_tier LIMIT 1", new Object[]{owner});
        byte[] exported = new DatabaseSnapshot(source).exportData();
        assertTrue(exported.length > 8);
        DatabaseSnapshot target = new DatabaseSnapshot(destination);
        target.restore(exported);
        assertEquals(owner, to.users.requireCurrentUserId());
        assertArrayEquals(exported, target.exportData());
    }

    @Test public void rejectsOccupiedDestinationWithoutWritingAnything() {
        to.bodyWeights.add(Weight.ofGrams(61_250), () -> {}, this::fail);
        DatabaseSnapshot target = new DatabaseSnapshot(destination);
        byte[] before = target.exportData();
        byte[] input = new DatabaseSnapshot(source).exportData();
        assertThrows(DatabaseSnapshot.Occupied.class, () -> target.restore(input));
        assertArrayEquals(before, target.exportData());
    }

    @Test public void truncatedAndWrongOwnerSnapshotsRollBackEvenAfterInsertingRows() {
        from.bodyWeights.add(Weight.ofGrams(70_000), () -> {}, this::fail);
        byte[] exported = new DatabaseSnapshot(source).exportData();
        DatabaseSnapshot target = new DatabaseSnapshot(destination);
        byte[] before = target.exportData();
        byte[] truncated = Arrays.copyOf(exported, exported.length - 1);
        assertThrows(IllegalArgumentException.class, () -> target.restore(truncated));
        assertArrayEquals(before, target.exportData());

        byte[] damaged = exported.clone();
        byte[] owner = from.users.requireCurrentUserId().getBytes(StandardCharsets.UTF_8);
        int firstMatch = indexOf(damaged, owner);
        assertTrue(firstMatch >= 0);
        // app_metadata is the first table, so break just its current-user pointer.
        damaged[firstMatch] = damaged[firstMatch] == 'x' ? (byte) 'y' : (byte) 'x';
        assertThrows(IllegalArgumentException.class, () -> target.restore(damaged));
        assertArrayEquals(before, target.exportData());
    }

    @Test public void malformedDateAndIncompatibleUnitRollBackTheWholeImport() {
        from.bodyWeights.add(Weight.ofGrams(75_000), () -> {}, this::fail);
        DatabaseSnapshot target = new DatabaseSnapshot(destination);
        byte[] before = target.exportData();
        byte[] data = new DatabaseSnapshot(source).exportData();
        int date = indexOf(data, "2026-09-21".getBytes(StandardCharsets.UTF_8));
        assertTrue(date > 0);
        data[date + 5] = '8';
        assertThrows(IllegalArgumentException.class, () -> target.restore(data));
        assertArrayEquals(before, target.exportData());
        source.getOpenHelper().getWritableDatabase().execSQL("UPDATE body_metric_definition SET unit='lb'");
        assertThrows(IllegalArgumentException.class, () -> new DatabaseSnapshot(source).exportData());
    }

    @Test public void activeWorkoutPreventsExportAndRestore() {
        SupportSQLiteDatabase sql = source.getOpenHelper().getWritableDatabase();
        sql.execSQL("INSERT INTO workout_session (id, owner_user_id, name, status, started_at,"
                + " time_zone, local_date, total_paused_ms, created_at, updated_at, sync_status)"
                + " VALUES ('active', ?, 'Push', 'ACTIVE', 1, 'UTC', '2026-09-21', 0, 1, 1, 'PENDING')",
                new Object[]{from.users.requireCurrentUserId()});
        DatabaseSnapshot snapshot = new DatabaseSnapshot(source);
        assertThrows(DatabaseSnapshot.Occupied.class, snapshot::exportData);
        byte[] valid = new DatabaseSnapshot(destination).exportData();
        assertThrows(DatabaseSnapshot.Occupied.class, () -> snapshot.restore(valid));
    }

    @Test public void inputAndGeneratedSnapshotsAreBounded() {
        DatabaseSnapshot target = new DatabaseSnapshot(destination);
        byte[] before = target.exportData();
        assertThrows(IllegalArgumentException.class,
                () -> target.restore(new byte[DatabaseSnapshot.MAX_BYTES + 1]));
        assertArrayEquals(before, target.exportData());

        char[] chars = new char[512 * 1024];
        Arrays.fill(chars, 'x');
        String large = new String(chars);
        source.getOpenHelper().getWritableDatabase().execSQL(
                "UPDATE exercise SET notes = ? WHERE id IN (SELECT id FROM exercise LIMIT 18)",
                new Object[]{large});
        assertThrows(IllegalArgumentException.class, () -> new DatabaseSnapshot(source).exportData());
    }

    private static int indexOf(byte[] bytes, byte[] target) {
        outer: for (int i = 0; i <= bytes.length - target.length; i++) {
            for (int j = 0; j < target.length; j++) {
                if (bytes[i + j] != target[j]) continue outer;
            }
            return i;
        }
        return -1;
    }
}
