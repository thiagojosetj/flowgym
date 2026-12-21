package io.github.thiagojosetj.gym.data.backup;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import androidx.room.Room;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.security.GeneralSecurityException;

import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.seed.CatalogSeeder;

@RunWith(AndroidJUnit4.class)
public class EncryptedSnapshotDeviceTest {
    private AppDatabase database() {
        return Room.inMemoryDatabaseBuilder(
                InstrumentationRegistry.getInstrumentation().getContext(), AppDatabase.class)
                .allowMainThreadQueries()
                .setQueryExecutor(Runnable::run)
                .setTransactionExecutor(Runnable::run)
                .build();
    }

    @Test public void encryptedSnapshotRestoresOnlyIntoEmptyDatabase() throws Exception {
        AppDatabase source = database();
        AppDatabase destination = database();
        try {
            SupportSQLiteDatabase sql = source.getOpenHelper().getWritableDatabase();
            sql.execSQL("INSERT INTO user_profile (id, is_local, created_at, updated_at)"
                    + " VALUES ('synthetic-user', 1, 1, 1)");
            sql.execSQL("INSERT INTO app_metadata (meta_key, meta_value) VALUES"
                    + " ('current_user_id', 'synthetic-user')");
            new CatalogSeeder(source, () -> InstrumentationRegistry.getInstrumentation().getTargetContext()
                    .getAssets().open(CatalogSeeder.ASSET_PATH), java.time.Clock.systemUTC()).seedIfNeeded();
            sql.execSQL("INSERT INTO body_measurement (id, owner_user_id, measured_at, offset_seconds,"
                    + " local_date, source, created_at, updated_at, sync_status)"
                    + " VALUES ('measurement', 'synthetic-user', 100, 0, '2026-09-21',"
                    + " 'MANUAL', 100, 100, 'PENDING')");

            sql.execSQL("INSERT INTO body_metric_definition (id, code, name, unit, sort_order)"
                    + " VALUES ('body-weight','WEIGHT','Peso','g',0)");
            sql.execSQL("INSERT INTO body_metric_value (id, measurement_id, metric_id, value)"
                    + " VALUES ('value','measurement','body-weight',74000)");

            DatabaseSnapshot origin = new DatabaseSnapshot(source);
            DatabaseSnapshot target = new DatabaseSnapshot(destination);
            byte[] snapshot = origin.exportData();
            char[] password = "synthetic-test-password".toCharArray();
            byte[] encrypted = BackupCipher.encrypt(snapshot, password);
            assertThrows(GeneralSecurityException.class, () ->
                    BackupCipher.decrypt(encrypted, "incorrect-test-password".toCharArray()));

            byte[] decrypted = BackupCipher.decrypt(encrypted, password);
            assertArrayEquals(snapshot, decrypted);
            target.restore(decrypted);
            assertArrayEquals(snapshot, target.exportData());
            assertThrows(DatabaseSnapshot.Occupied.class, () -> target.restore(decrypted));
            assertArrayEquals(snapshot, target.exportData());
        } finally {
            destination.close();
            source.close();
        }
    }
}
