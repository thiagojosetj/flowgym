package io.github.thiagojosetj.gym.data.prefs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import io.github.thiagojosetj.gym.data.prefs.SecureTokenStore.AuthSession;
import io.github.thiagojosetj.gym.data.prefs.SecureTokenStore.SoftwareAesGcmCipherBox;

public class SecureTokenStoreTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void encryptsTokensOnDiskWithoutLeakingPlaintextSecrets() throws Exception {
        File file = new File(temp.getRoot(), SecureTokenStore.FILE_NAME);
        byte[] key = new byte[32];
        for (int i = 0; i < key.length; i++) {
            key[i] = (byte) (i + 7);
        }
        SecureTokenStore store = new SecureTokenStore(file, new SoftwareAesGcmCipherBox(key));
        AuthSession session = new AuthSession(
                "user-uuid-123",
                "athlete@flowgym.app",
                "Thiago",
                "super-secret-access-jwt",
                "super-secret-refresh-opaque",
                1_800_000_000_000L,
                "Pixel 9",
                "https://api.flowgym.app");

        store.save(session);
        assertTrue(file.exists());

        String rawBytesOnDisk = new String(Files.readAllBytes(file.toPath()), StandardCharsets.ISO_8859_1);
        assertFalse(rawBytesOnDisk.contains("super-secret-access-jwt"));
        assertFalse(rawBytesOnDisk.contains("super-secret-refresh-opaque"));
        assertFalse(rawBytesOnDisk.contains("athlete@flowgym.app"));

        AuthSession loaded = store.load();
        assertNotNull(loaded);
        assertEquals("user-uuid-123", loaded.userId);
        assertEquals("athlete@flowgym.app", loaded.email);
        assertEquals("Thiago", loaded.displayName);
        assertEquals("super-secret-access-jwt", loaded.accessToken);
        assertEquals("super-secret-refresh-opaque", loaded.refreshToken);
        assertEquals(1_800_000_000_000L, loaded.accessTokenExpiresAtMs);
        assertEquals("Pixel 9", loaded.deviceLabel);
        assertEquals("https://api.flowgym.app", loaded.serverBaseUrl);
    }

    @Test
    public void clearsAndRecoversSafelyWhenCiphertextIsCorruptedOrKeyChanges() throws Exception {
        File file = new File(temp.getRoot(), SecureTokenStore.FILE_NAME);
        byte[] key1 = new byte[32];
        byte[] key2 = new byte[32];
        key2[0] = 42;
        SecureTokenStore store1 = new SecureTokenStore(file, new SoftwareAesGcmCipherBox(key1));
        store1.save(new AuthSession("u1", "a@b.c", null, "acc", "ref", 1000L, "S24", "https://x"));

        // Different key fails GCM auth tag -> must clear file and return null instead of crashing.
        SecureTokenStore store2 = new SecureTokenStore(file, new SoftwareAesGcmCipherBox(key2));
        assertNull(store2.load());
        assertFalse(file.exists());
    }

    @Test
    public void clearRemovesPersistedSessionFile() throws Exception {
        File file = new File(temp.getRoot(), SecureTokenStore.FILE_NAME);
        SecureTokenStore store = new SecureTokenStore(file, new SoftwareAesGcmCipherBox(new byte[32]));
        store.save(new AuthSession("u1", "a@b.c", null, "acc", "ref", 1000L, "S24", "https://x"));
        assertTrue(file.exists());

        store.clear();
        assertFalse(file.exists());
        assertNull(store.load());
    }
}
