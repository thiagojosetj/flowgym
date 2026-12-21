package io.github.thiagojosetj.gym.data.backup;

import static org.junit.Assert.*;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;

public class BackupCipherTest {
    @Test public void freshFilesRequireTheOriginalPasswordAndAreAuthenticatedAsAWhole() throws Exception {
        char[] password = "simulação-local-01".toCharArray();
        byte[] records = "Dados sintéticos".getBytes(StandardCharsets.UTF_8);
        byte[] file = BackupCipher.encrypt(records, password);
        assertFalse(Arrays.equals(file, BackupCipher.encrypt(records, password)));
        assertArrayEquals(records, BackupCipher.decrypt(file, password));
        assertThrows(GeneralSecurityException.class,
                () -> BackupCipher.decrypt(file, "outra-senha-local".toCharArray()));
        for (int index : new int[]{7, 12, file.length - 1}) {
            byte[] damaged = file.clone();
            damaged[index] ^= 1;
            assertThrows(GeneralSecurityException.class, () -> BackupCipher.decrypt(damaged, password));
        }
        assertThrows(GeneralSecurityException.class,
                () -> BackupCipher.decrypt(Arrays.copyOf(file, file.length - 1), password));
    }

    @Test public void rejectsUnsupportedInputSizes() {
        char[] password = "simulação-local-02".toCharArray();
        assertThrows(GeneralSecurityException.class,
                () -> BackupCipher.encrypt(new byte[]{1}, new char[11]));
        assertThrows(GeneralSecurityException.class,
                () -> BackupCipher.encrypt(new byte[]{1}, new char[129]));
        assertThrows(GeneralSecurityException.class,
                () -> BackupCipher.encrypt(new byte[DatabaseSnapshot.MAX_BYTES + 1], password));
        assertThrows(GeneralSecurityException.class,
                () -> BackupCipher.decrypt(new byte[BackupCipher.MAX_FILE + 1], password));
    }
}
