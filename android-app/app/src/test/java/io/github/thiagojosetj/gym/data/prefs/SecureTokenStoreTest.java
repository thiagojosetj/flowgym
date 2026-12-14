package io.github.thiagojosetj.gym.data.prefs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.GeneralSecurityException;
import java.security.Provider;
import java.security.Security;
import java.util.ArrayList;
import java.util.List;

import javax.crypto.Cipher;

import io.github.thiagojosetj.gym.data.prefs.SecureTokenStore.AuthSession;
import io.github.thiagojosetj.gym.data.prefs.SecureTokenStore.SoftwareAesGcmCipherBox;

public class SecureTokenStoreTest {

    private static final List<RemovedProvider> REMOVED_PROVIDERS = new ArrayList<>();

    private record RemovedProvider(Provider provider, int oneBasedPosition) {
    }

    @BeforeClass
    public static void isolateFromRobolectricConscrypt() throws Exception {
        // When Robolectric runs earlier in the same test worker JVM, it inserts Conscrypt at
        // position 1, which breaks Oracle JDK 21's JarVerifier when SunJCE initializes later.
        REMOVED_PROVIDERS.clear();
        Provider[] current = Security.getProviders();
        for (int i = 0; i < current.length; i++) {
            Provider p = current[i];
            if (p.getClass().getName().startsWith("org.conscrypt.")
                    || "Conscrypt".equalsIgnoreCase(p.getName())) {
                REMOVED_PROVIDERS.add(new RemovedProvider(p, i + 1));
                Security.removeProvider(p.getName());
            }
        }
        Cipher.getInstance("AES/GCM/NoPadding");
    }

    @AfterClass
    public static void restoreSecurityProviders() {
        for (int i = REMOVED_PROVIDERS.size() - 1; i >= 0; i--) {
            RemovedProvider removed = REMOVED_PROVIDERS.get(i);
            Security.insertProviderAt(removed.provider(), removed.oneBasedPosition());
        }
        REMOVED_PROVIDERS.clear();
    }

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

    @Test
    public void rejectsAndClearsOversizedTokenFileWithoutCallingCipher() throws Exception {
        File file = new File(temp.getRoot(), SecureTokenStore.FILE_NAME);
        Files.write(file.toPath(), new byte[SecureTokenStore.MAX_TOKEN_FILE_BYTES + 1]);

        SecureTokenStore store = new SecureTokenStore(file, new SecureTokenStore.CipherBox() {
            @Override
            public byte[] encrypt(byte[] plaintext) {
                throw new AssertionError("encrypt must not be called");
            }

            @Override
            public byte[] decrypt(byte[] ciphertext) {
                throw new AssertionError("must not decrypt oversized file");
            }
        });

        assertNull(store.load());
        assertFalse(file.exists());
    }

    @Test
    public void softwareCipherRejectsTruncatedCiphertextAndSaveCleansTempFiles() throws Exception {
        SoftwareAesGcmCipherBox cipherBox = new SoftwareAesGcmCipherBox(new byte[32]);
        try {
            cipherBox.decrypt(new byte[] {1, 2});
            org.junit.Assert.fail("Expected GeneralSecurityException for truncated ciphertext");
        } catch (GeneralSecurityException expected) {
            assertTrue(expected.getMessage() != null && !expected.getMessage().isEmpty());
        }

        File file = new File(temp.getRoot(), SecureTokenStore.FILE_NAME);
        File tempFile = new File(temp.getRoot(), SecureTokenStore.FILE_NAME + ".tmp");
        SecureTokenStore store = new SecureTokenStore(file, cipherBox);
        store.save(new AuthSession("u1", "a@b.c", null, "acc1", "ref1", 1000L, "S24", "https://x"));
        store.save(new AuthSession("u1", "a@b.c", null, "acc2", "ref2", 2000L, "S24", "https://x"));

        assertFalse(tempFile.exists());
        AuthSession loaded = store.load();
        assertNotNull(loaded);
        assertEquals("acc2", loaded.accessToken);

        Files.write(tempFile.toPath(), new byte[] {9, 9});
        store.clear();
        assertFalse(file.exists());
        assertFalse(tempFile.exists());
    }
}
