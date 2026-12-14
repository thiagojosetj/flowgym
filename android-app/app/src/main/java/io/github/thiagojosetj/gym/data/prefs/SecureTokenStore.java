package io.github.thiagojosetj.gym.data.prefs;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.util.Objects;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Encrypted local persistence for authentication tokens and session metadata (docs/SYNC.md §9,
 * ADR-0046).
 *
 * <p>Stores ciphertext in {@link Context#getNoBackupFilesDir()}, which is excluded from cloud backup
 * and device-to-device transfer (neither {@code backup_rules.xml} nor
 * {@code data_extraction_rules.xml} includes {@code file} domain entries), encrypted with AES-256-GCM
 * backed by {@code AndroidKeyStore} in production.
 */
public final class SecureTokenStore {

    private static final String TAG = "SecureTokenStore";
    public static final String FILE_NAME = "flowgym_auth_tokens.enc";
    private static final String ANDROID_KEYSTORE = "AndroidKeyStore";
    private static final String KEY_ALIAS = "flowgym_auth_session_v1";
    private static final String AES_GCM_NO_PADDING = "AES/GCM/NoPadding";
    private static final int GCM_IV_LENGTH_BYTES = 12;
    private static final int GCM_TAG_LENGTH_BITS = 128;

    public static final class AuthSession {
        @NonNull
        public final String userId;
        @NonNull
        public final String email;
        @Nullable
        public final String displayName;
        @NonNull
        public final String accessToken;
        @NonNull
        public final String refreshToken;
        public final long accessTokenExpiresAtMs;
        @NonNull
        public final String deviceLabel;
        @NonNull
        public final String serverBaseUrl;

        public AuthSession(
                @NonNull String userId,
                @NonNull String email,
                @Nullable String displayName,
                @NonNull String accessToken,
                @NonNull String refreshToken,
                long accessTokenExpiresAtMs,
                @NonNull String deviceLabel,
                @NonNull String serverBaseUrl) {
            this.userId = Objects.requireNonNull(userId, "userId");
            this.email = Objects.requireNonNull(email, "email");
            this.displayName = displayName;
            this.accessToken = Objects.requireNonNull(accessToken, "accessToken");
            this.refreshToken = Objects.requireNonNull(refreshToken, "refreshToken");
            this.accessTokenExpiresAtMs = accessTokenExpiresAtMs;
            this.deviceLabel = Objects.requireNonNull(deviceLabel, "deviceLabel");
            this.serverBaseUrl = Objects.requireNonNull(serverBaseUrl, "serverBaseUrl");
        }

        public AuthSession withTokens(
                @NonNull String newAccessToken,
                @NonNull String newRefreshToken,
                long newExpiresAtMs) {
            return new AuthSession(
                    userId,
                    email,
                    displayName,
                    newAccessToken,
                    newRefreshToken,
                    newExpiresAtMs,
                    deviceLabel,
                    serverBaseUrl);
        }
    }

    /** Pluggable AEAD cipher abstraction so JVM/Robolectric tests do not require hardware Keystore. */
    public interface CipherBox {
        byte[] encrypt(byte[] plaintext) throws GeneralSecurityException;

        byte[] decrypt(byte[] ciphertext) throws GeneralSecurityException;
    }

    private final File storageFile;
    private final CipherBox cipherBox;
    private final Object lock = new Object();

    public static SecureTokenStore forProduction(Context context) {
        File file = new File(context.getApplicationContext().getNoBackupFilesDir(), FILE_NAME);
        return new SecureTokenStore(file, new AndroidKeystoreCipherBox());
    }

    public SecureTokenStore(File storageFile, CipherBox cipherBox) {
        this.storageFile = Objects.requireNonNull(storageFile, "storageFile");
        this.cipherBox = Objects.requireNonNull(cipherBox, "cipherBox");
    }

    private static final int PAYLOAD_FORMAT_VERSION = 1;
    static final int MAX_TOKEN_FILE_BYTES = 64 * 1024;

    @Nullable
    public AuthSession load() {
        synchronized (lock) {
            if (!storageFile.exists()) {
                return null;
            }
            try {
                byte[] encrypted = readAll(storageFile);
                byte[] plain = cipherBox.decrypt(encrypted);
                DataInputStream in = new DataInputStream(new ByteArrayInputStream(plain));
                int version = in.readInt();
                if (version != PAYLOAD_FORMAT_VERSION) {
                    throw new IOException("Unsupported session payload version");
                }
                String userId = in.readUTF();
                String email = in.readUTF();
                String displayName = in.readBoolean() ? in.readUTF() : null;
                String accessToken = in.readUTF();
                String refreshToken = in.readUTF();
                long expiresAtMs = in.readLong();
                String deviceLabel = in.readUTF();
                String serverBaseUrl = in.readUTF();
                return new AuthSession(userId, email, displayName, accessToken, refreshToken,
                        expiresAtMs, deviceLabel, serverBaseUrl);
            } catch (IOException | GeneralSecurityException | RuntimeException e) {
                // Corrupt file or invalidated Keystore key after backup/lock change: wipe safely.
                safeWarn("Failed to decrypt auth session; clearing stored tokens");
                clear();
                return null;
            }
        }
    }

    public void save(@NonNull AuthSession session) {
        Objects.requireNonNull(session, "session");
        synchronized (lock) {
            try {
                ByteArrayOutputStream encoded = new ByteArrayOutputStream();
                DataOutputStream out = new DataOutputStream(encoded);
                out.writeInt(PAYLOAD_FORMAT_VERSION);
                out.writeUTF(session.userId);
                out.writeUTF(session.email);
                out.writeBoolean(session.displayName != null);
                if (session.displayName != null) {
                    out.writeUTF(session.displayName);
                }
                out.writeUTF(session.accessToken);
                out.writeUTF(session.refreshToken);
                out.writeLong(session.accessTokenExpiresAtMs);
                out.writeUTF(session.deviceLabel);
                out.writeUTF(session.serverBaseUrl);
                out.flush();

                byte[] encrypted = cipherBox.encrypt(encoded.toByteArray());
                File parent = storageFile.getParentFile();
                if (parent != null && !parent.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    parent.mkdirs();
                }
                File temp = tempFileFor(storageFile);
                boolean moved = false;
                try {
                    try (FileOutputStream fileOut = new FileOutputStream(temp, false)) {
                        fileOut.write(encrypted);
                        fileOut.getFD().sync();
                    }
                    moveReplacing(temp, storageFile);
                    moved = true;
                } finally {
                    if (!moved && temp.exists()) {
                        //noinspection ResultOfMethodCallIgnored
                        temp.delete();
                    }
                }
            } catch (GeneralSecurityException | IOException e) {
                throw new IllegalStateException("Failed to persist auth session securely", e);
            }
        }
    }

    public void clear() {
        synchronized (lock) {
            if (storageFile.exists() && !storageFile.delete()) {
                safeWarn("Could not delete token file");
            }
            File temp = tempFileFor(storageFile);
            if (temp.exists() && !temp.delete()) {
                safeWarn("Could not delete temporary token file");
            }
        }
    }

    private static File tempFileFor(File target) {
        return new File(target.getParentFile(), target.getName() + ".tmp");
    }

    private static void moveReplacing(File source, File target) throws IOException {
        try {
            Files.move(source.toPath(), target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void safeWarn(String message) {
        try {
            Log.w(TAG, message);
        } catch (RuntimeException ignored) {
            // Unmocked android.util.Log on pure JVM unit tests.
        }
    }

    private static byte[] readAll(File file) throws IOException {
        if (file.length() > MAX_TOKEN_FILE_BYTES) {
            throw new IOException("Token file exceeds maximum size");
        }
        try (FileInputStream in = new FileInputStream(file);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int total = 0;
            int read;
            while ((read = in.read(buf)) != -1) {
                total += read;
                if (total > MAX_TOKEN_FILE_BYTES) {
                    throw new IOException("Token file exceeds maximum size");
                }
                out.write(buf, 0, read);
            }
            return out.toByteArray();
        }
    }

    /** Hardware-backed AES-256-GCM cipher stored in AndroidKeyStore. */
    private static final class AndroidKeystoreCipherBox implements CipherBox {

        @Override
        public byte[] encrypt(byte[] plaintext) throws GeneralSecurityException {
            SecretKey key = getOrCreateKey();
            Cipher cipher = Cipher.getInstance(AES_GCM_NO_PADDING);
            cipher.init(Cipher.ENCRYPT_MODE, key);
            byte[] iv = cipher.getIV();
            byte[] cipherBytes = cipher.doFinal(plaintext);
            ByteBuffer buffer = ByteBuffer.allocate(4 + iv.length + cipherBytes.length);
            buffer.putInt(iv.length);
            buffer.put(iv);
            buffer.put(cipherBytes);
            return buffer.array();
        }

        @Override
        public byte[] decrypt(byte[] ciphertext) throws GeneralSecurityException {
            if (ciphertext == null || ciphertext.length < 4) {
                throw new GeneralSecurityException("Ciphertext too short");
            }
            ByteBuffer buffer = ByteBuffer.wrap(ciphertext);
            int ivLen = buffer.getInt();
            if (ivLen < 8 || ivLen > 32 || ivLen > buffer.remaining()) {
                throw new GeneralSecurityException("Invalid IV length");
            }
            byte[] iv = new byte[ivLen];
            buffer.get(iv);
            byte[] encrypted = new byte[buffer.remaining()];
            buffer.get(encrypted);
            SecretKey key = getOrCreateKey();
            Cipher cipher = Cipher.getInstance(AES_GCM_NO_PADDING);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
            return cipher.doFinal(encrypted);
        }

        private static SecretKey getOrCreateKey() throws GeneralSecurityException {
            try {
                KeyStore keyStore = KeyStore.getInstance(ANDROID_KEYSTORE);
                keyStore.load(null);
                if (keyStore.containsAlias(KEY_ALIAS)) {
                    KeyStore.Entry entry = keyStore.getEntry(KEY_ALIAS, null);
                    if (entry instanceof KeyStore.SecretKeyEntry secretKeyEntry) {
                        return secretKeyEntry.getSecretKey();
                    }
                }
                KeyGenerator keyGenerator = KeyGenerator.getInstance(
                        KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE);
                keyGenerator.init(new KeyGenParameterSpec.Builder(
                        KEY_ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build());
                return keyGenerator.generateKey();
            } catch (IOException e) {
                throw new GeneralSecurityException("KeyStore access failed", e);
            }
        }
    }

    /** Software AES-256-GCM cipher for JVM/Robolectric tests without AndroidKeyStore provider. */
    public static final class SoftwareAesGcmCipherBox implements CipherBox {

        private final SecretKey key;
        private final SecureRandom random = new SecureRandom();

        public SoftwareAesGcmCipherBox(byte[] rawKey32Bytes) {
            if (rawKey32Bytes == null || rawKey32Bytes.length != 32) {
                throw new IllegalArgumentException("AES-256 key must be 32 bytes");
            }
            this.key = new SecretKeySpec(rawKey32Bytes, "AES");
        }

        @Override
        public byte[] encrypt(byte[] plaintext) throws GeneralSecurityException {
            byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(AES_GCM_NO_PADDING);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
            byte[] cipherBytes = cipher.doFinal(plaintext);
            ByteBuffer buffer = ByteBuffer.allocate(4 + iv.length + cipherBytes.length);
            buffer.putInt(iv.length);
            buffer.put(iv);
            buffer.put(cipherBytes);
            return buffer.array();
        }

        @Override
        public byte[] decrypt(byte[] ciphertext) throws GeneralSecurityException {
            if (ciphertext == null || ciphertext.length < 4) {
                throw new GeneralSecurityException("Ciphertext too short");
            }
            ByteBuffer buffer = ByteBuffer.wrap(ciphertext);
            int ivLen = buffer.getInt();
            if (ivLen != GCM_IV_LENGTH_BYTES || ivLen > buffer.remaining()) {
                throw new GeneralSecurityException("Invalid IV length");
            }
            byte[] iv = new byte[ivLen];
            buffer.get(iv);
            byte[] encrypted = new byte[buffer.remaining()];
            buffer.get(encrypted);
            Cipher cipher = Cipher.getInstance(AES_GCM_NO_PADDING);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
            return cipher.doFinal(encrypted);
        }
    }
}
