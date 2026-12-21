package io.github.thiagojosetj.gym.data.repository;

import android.content.ContentResolver;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.function.Consumer;

import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.data.backup.BackupCipher;
import io.github.thiagojosetj.gym.data.backup.DatabaseSnapshot;
import io.github.thiagojosetj.gym.data.local.AppDatabase;

/** One user-selected local document. Never cache a URI, password or unencrypted file. */
public final class BackupRepository {
    public enum Result { SUCCESS, OCCUPIED, INVALID, UNAVAILABLE }

    private final ContentResolver resolver;
    private final DatabaseSnapshot snapshot;
    private final AppExecutors executors;

    public BackupRepository(ContentResolver resolver, AppDatabase db, AppExecutors executors) {
        this.resolver = resolver;
        this.snapshot = new DatabaseSnapshot(db);
        this.executors = executors;
    }

    public void exportTo(Uri uri, char[] password, Consumer<Result> callback) {
        transfer(uri, password, false, callback);
    }

    public void restoreFrom(Uri uri, char[] password, Consumer<Result> callback) {
        transfer(uri, password, true, callback);
    }

    private void transfer(Uri uri, char[] password, boolean restore, Consumer<Result> callback) {
        executors.runOnDisk(() -> {
            byte[] clear = null;
            try {
                if (!localDocument(uri)) return Result.UNAVAILABLE;
                if (password == null) return Result.INVALID;
                if (restore) {
                    clear = BackupCipher.decrypt(read(uri), password);
                    snapshot.restore(clear);
                } else {
                    clear = snapshot.exportData();
                    byte[] file = BackupCipher.encrypt(clear, password);
                    try (OutputStream out = resolver.openOutputStream(uri, "wt")) {
                        if (out == null) throw new IOException();
                        out.write(file);
                    }
                    // A provider may fail late or truncate the file without failing write().
                    if (!Arrays.equals(file, read(uri))) return Result.UNAVAILABLE;
                }
                return Result.SUCCESS;
            } catch (DatabaseSnapshot.Occupied e) {
                return Result.OCCUPIED;
            } catch (GeneralSecurityException | IllegalArgumentException | android.database.SQLException e) {
                return Result.INVALID;
            } catch (IOException | SecurityException e) {
                return Result.UNAVAILABLE;
            } finally {
                if (clear != null) Arrays.fill(clear, (byte) 0);
                if (password != null) Arrays.fill(password, '\0');
            }
        }, callback, ignored -> callback.accept(Result.UNAVAILABLE));
    }

    // EXTRA_LOCAL_ONLY is a picker hint. Also restrict the returned URI to Android local storage.
    static boolean localDocument(Uri uri) {
        if (uri == null || !ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) return false;
        String authority = uri.getAuthority();
        return ("com.android.externalstorage.documents".equals(authority)
                || "com.android.providers.downloads.documents".equals(authority))
                && uri.getPathSegments().size() == 2
                && "document".equals(uri.getPathSegments().get(0));
    }

    private byte[] read(Uri uri) throws IOException {
        try (InputStream in = resolver.openInputStream(uri)) {
            if (in == null) throw new IOException();
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            byte[] buffer = new byte[16 * 1024];
            int count;
            while ((count = in.read(buffer)) != -1) {
                if (count <= 0 || count > BackupCipher.MAX_FILE - data.size()) throw new IOException();
                data.write(buffer, 0, count);
            }
            return data.toByteArray();
        }
    }
}
