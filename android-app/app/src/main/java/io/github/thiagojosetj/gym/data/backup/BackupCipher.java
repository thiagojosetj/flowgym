package io.github.thiagojosetj.gym.data.backup;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/** Version one uses a fixed work factor. No cost, algorithm or length comes from the file. */
public final class BackupCipher {
    private static final byte[] MAGIC = {'F', 'L', 'O', 'W', 'G', 'Y', 'M', 1};
    private static final int SALT = 16;
    private static final int NONCE = 12;
    private static final int TAG = 16;
    private static final int HEADER = MAGIC.length + SALT + NONCE;
    public static final int MAX_FILE = DatabaseSnapshot.MAX_BYTES + HEADER + TAG;
    private static final int ITERATIONS = 600_000;

    private BackupCipher() {}

    public static byte[] encrypt(byte[] input, char[] password) throws GeneralSecurityException {
        if (input == null || input.length == 0 || input.length > DatabaseSnapshot.MAX_BYTES) {
            throw new GeneralSecurityException();
        }
        byte[] header = new byte[HEADER];
        new SecureRandom().nextBytes(header);
        System.arraycopy(MAGIC, 0, header, 0, MAGIC.length);
        Cipher cipher = init(Cipher.ENCRYPT_MODE, header, password);
        byte[] file = Arrays.copyOf(header, HEADER + input.length + TAG);
        int length = cipher.doFinal(input, 0, input.length, file, HEADER);
        if (length != input.length + TAG) throw new GeneralSecurityException();
        return file;
    }

    public static byte[] decrypt(byte[] file, char[] password) throws GeneralSecurityException {
        if (file == null || file.length <= HEADER + TAG || file.length > MAX_FILE
                || !Arrays.equals(MAGIC, Arrays.copyOf(file, MAGIC.length))) {
            throw new GeneralSecurityException();
        }
        Cipher cipher = init(Cipher.DECRYPT_MODE, Arrays.copyOf(file, HEADER), password);
        // Authenticate the entire file before making even one record available to the database.
        return cipher.doFinal(file, HEADER, file.length - HEADER);
    }

    private static Cipher init(int mode, byte[] header, char[] password)
            throws GeneralSecurityException {
        if (password == null || password.length < 12 || password.length > 128) {
            throw new GeneralSecurityException();
        }
        byte[] salt = Arrays.copyOfRange(header, MAGIC.length, MAGIC.length + SALT);
        PBEKeySpec spec = new PBEKeySpec(password, salt, ITERATIONS, 256);
        byte[] key = null;
        try {
            key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(TAG * 8, header, HEADER - NONCE, NONCE));
            cipher.updateAAD(header);
            return cipher;
        } finally {
            spec.clearPassword();
            if (key != null) Arrays.fill(key, (byte) 0);
        }
    }
}
