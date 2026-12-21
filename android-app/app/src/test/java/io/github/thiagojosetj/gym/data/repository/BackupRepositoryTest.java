package io.github.thiagojosetj.gym.data.repository;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.content.ContentResolver;
import android.content.Context;
import android.net.Uri;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.shadows.ShadowContentResolver;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestContainers;

@RunWith(AndroidJUnit4.class)
public class BackupRepositoryTest {
    @Rule public final InstantTaskExecutorRule instant = new InstantTaskExecutorRule();

    private static final Uri LOCAL = Uri.parse("content://com.android.externalstorage.documents/document/primary%3AFiles%2Ftest.flowgym");
    private static char[] password() { return "senha-sintética-do-teste".toCharArray(); }

    @Test public void acceptsOnlyLocalDocumentProviders() {
        assertTrue(BackupRepository.localDocument(LOCAL));
        assertTrue(BackupRepository.localDocument(Uri.parse("content://com.android.providers.downloads.documents/document/123")));
        assertFalse(BackupRepository.localDocument(Uri.parse("content://cloud.example/document/1")));
        assertFalse(BackupRepository.localDocument(Uri.parse("file:///Documents/test.flowgym")));
        assertFalse(BackupRepository.localDocument(Uri.parse("content://com.android.externalstorage.documents/tree/private")));
        assertFalse(BackupRepository.localDocument(null));
    }

    @Test public void verifiesFileAfterCloseAndNeverReplacesDataInUse() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        ContentResolver resolver = context.getContentResolver();
        ShadowContentResolver provider = shadowOf(resolver);
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        provider.registerOutputStream(LOCAL, file);
        provider.registerInputStreamSupplier(LOCAL, () -> new ByteArrayInputStream(file.toByteArray()));
        AppDatabase source = TestContainers.inMemoryDatabase();
        AppDatabase destination = TestContainers.inMemoryDatabase();
        try {
            AppContainer from = TestContainers.create(source);
            AppContainer to = TestContainers.create(destination);
            from.start();
            to.start();
            from.bodyWeights.add(Weight.ofGrams(74_000), () -> {}, e -> { throw new AssertionError(e); });
            AtomicReference<BackupRepository.Result> status = new AtomicReference<>();
            char[] first = password();
            from.backups.exportTo(LOCAL, first, status::set);
            assertEquals(BackupRepository.Result.SUCCESS, status.get());
            assertArrayEquals(new char[first.length], first);
            assertTrue(file.size() > 0);
            assertFalse(file.toString("ISO-8859-1").contains(from.users.requireCurrentUserId()));

            to.backups.restoreFrom(LOCAL, "outra-senha-inválida".toCharArray(), status::set);
            assertEquals(BackupRepository.Result.INVALID, status.get());
            assertNotEquals(from.users.requireCurrentUserId(), to.users.requireCurrentUserId());
            to.backups.restoreFrom(LOCAL, password(), status::set);
            assertEquals(BackupRepository.Result.SUCCESS, status.get());
            assertEquals(from.users.requireCurrentUserId(), to.users.requireCurrentUserId());
            assertEquals(74_000L, LiveDataTestUtil.getOrAwaitValue(to.bodyWeights.observe())
                    .entries().get(0).weight().grams());
            to.backups.restoreFrom(LOCAL, password(), status::set);
            assertEquals(BackupRepository.Result.OCCUPIED, status.get());
            provider.registerInputStreamSupplier(LOCAL, () -> new ByteArrayInputStream(new byte[1]));
            from.backups.exportTo(LOCAL, password(), status::set);
            assertEquals(BackupRepository.Result.UNAVAILABLE, status.get());
        } finally {
            destination.close();
            source.close();
        }
    }
}
