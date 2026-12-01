package io.github.thiagojosetj.gym.testutil;

import android.content.Context;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import java.io.File;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.prefs.SecureTokenStore;
import io.github.thiagojosetj.gym.data.prefs.UiPreferences;
import io.github.thiagojosetj.gym.data.remote.HttpTransport;
import io.github.thiagojosetj.gym.data.seed.CatalogSeeder;
import io.github.thiagojosetj.gym.domain.util.IdGenerator;
import io.github.thiagojosetj.gym.service.RoutineReminderScheduler;
import io.github.thiagojosetj.gym.service.SyncScheduler;

/** Builds an {@link AppContainer} over an in-memory database with synchronous executors. */
public final class TestContainers {

    public static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-09-21T12:00:00Z"), ZoneOffset.UTC);

    private TestContainers() {
    }

    public static AppDatabase inMemoryDatabase() {
        return inMemoryDatabase(ApplicationProvider.getApplicationContext());
    }

    /** Everything runs on the calling thread: deterministic tests, no idling resources needed. */
    public static AppDatabase inMemoryDatabase(Context context) {
        return Room.inMemoryDatabaseBuilder(context, AppDatabase.class)
                .allowMainThreadQueries() // tests only
                .setQueryExecutor(Runnable::run)
                .setTransactionExecutor(Runnable::run)
                .build();
    }

    public static AppExecutors directExecutors() {
        return new AppExecutors(Runnable::run, Runnable::run);
    }

    /** Container with the real bundled catalog; call {@link AppContainer#start()} to seed it. */
    public static AppContainer create(AppDatabase database) {
        return create(ApplicationProvider.getApplicationContext(), database);
    }

    public static AppContainer create(Context context, AppDatabase database) {
        return create(context, database, FIXED_CLOCK);
    }

    /** Same, with a clock the test can move forward (sessions, pauses, rest). */
    public static AppContainer create(Context context, AppDatabase database, Clock clock) {
        return create(context, database, clock, RoutineReminderScheduler.noOpGateway());
    }

    public static AppContainer create(Context context, AppDatabase database, Clock clock,
                                      RoutineReminderScheduler.WorkGateway reminderGateway) {
        return create(context, database, clock, reminderGateway,
                request -> {
                    throw new java.io.IOException("Offline in unit test");
                },
                SyncScheduler.noOpGateway());
    }

    public static AppContainer create(Context context, AppDatabase database, Clock clock,
                                      RoutineReminderScheduler.WorkGateway reminderGateway,
                                      HttpTransport httpTransport,
                                      SyncScheduler.WorkGateway syncWorkGateway) {
        File tokenFile = new File(context.getNoBackupFilesDir(), SecureTokenStore.FILE_NAME);
        if (tokenFile.exists()) {
            //noinspection ResultOfMethodCallIgnored
            tokenFile.delete();
        }
        SecureTokenStore tokenStore = new SecureTokenStore(
                tokenFile, robolectricTestCipherBox());
        return new AppContainer(database, directExecutors(), clock, ZoneOffset.UTC, IdGenerator.UUID_V7,
                () -> context.getAssets().open(CatalogSeeder.ASSET_PATH),
                new UiPreferences(context.getSharedPreferences(UiPreferences.FILE_NAME, Context.MODE_PRIVATE)),
                reminderGateway, tokenStore, httpTransport, syncWorkGateway);
    }

    /**
     * Lightweight symmetric cipher for Robolectric tests (avoids {@code javax.crypto.JarVerifier}
     * crash under Robolectric + Conscrypt; real AES-256-GCM is tested in {@code SecureTokenStoreTest}).
     */
    public static SecureTokenStore.CipherBox robolectricTestCipherBox() {
        return new SecureTokenStore.CipherBox() {
            @Override
            public byte[] encrypt(byte[] plaintext) {
                byte[] out = new byte[plaintext.length];
                for (int i = 0; i < plaintext.length; i++) {
                    out[i] = (byte) (plaintext[i] ^ 0x5A);
                }
                return out;
            }

            @Override
            public byte[] decrypt(byte[] ciphertext) {
                return encrypt(ciphertext);
            }
        };
    }
}
