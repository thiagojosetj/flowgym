package io.github.thiagojosetj.gym.update;

import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.content.pm.SigningInfoException;
import android.os.Build;

import androidx.annotation.RequiresApi;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** The APK is a replacement for this release installation, never a general package installer. */
final class ApkChecks {
    static final String PACKAGE = "io.github.thiagojosetj.flowgym";
    static final String PIN = "9f15544fca484d8a8666698e8a6e0f8bf82cfe24e822b987627eaf9416117048";
    private static final int FLAGS = PackageManager.GET_SIGNING_CERTIFICATES | PackageManager.GET_PERMISSIONS;

    private ApkChecks() {}

    record Identity(String packageName, String version, long code, int targetSdk,
                    boolean development, String signer, List<String> permissions) {}

    static void checkArchive(PackageManager manager, File apk, UpdateRelease release) throws IOException {
        try {
            PackageInfo current = manager.getPackageInfo(PACKAGE, FLAGS);
            PackageInfo archive = manager.getPackageArchiveInfo(apk.getAbsolutePath(), FLAGS);
            require(archive != null && (archive.splitNames == null || archive.splitNames.length == 0));
            SigningInfo signing = Build.VERSION.SDK_INT >= 36
                    ? verifiedSigner(apk)
                    : archive.signingInfo;
            verify(identity(current, current.signingInfo), identity(archive, signing), release);
        } catch (PackageManager.NameNotFoundException e) {
            throw new IOException("Cannot verify installed package", e);
        }
    }

    @RequiresApi(36)
    private static SigningInfo verifiedSigner(File apk) throws IOException {
        try {
            return PackageManager.getVerifiedSigningInfo(apk.getAbsolutePath(), SigningInfo.VERSION_SIGNING_BLOCK_V2);
        } catch (SigningInfoException error) {
            throw new IOException("Cannot verify APK signature", error);
        }
    }

    private static Identity identity(PackageInfo info, SigningInfo signing) throws IOException {
        ApplicationInfo app = info.applicationInfo;
        require(app != null && app.minSdkVersion <= Build.VERSION.SDK_INT);
        require(signing != null && !signing.hasMultipleSigners());
        Signature[] history = signing.getSigningCertificateHistory();
        require(history != null && history.length == 1);
        boolean development = (app.flags & (ApplicationInfo.FLAG_DEBUGGABLE | ApplicationInfo.FLAG_TEST_ONLY)) != 0;
        return new Identity(info.packageName, info.versionName, info.getLongVersionCode(), app.targetSdkVersion,
                development, hex(sha256().digest(history[0].toByteArray())),
                info.requestedPermissions == null ? Collections.emptyList() : Arrays.asList(info.requestedPermissions));
    }

    static void verify(Identity current, Identity candidate, UpdateRelease release) throws IOException {
        ReleaseMetadata.validate(release);
        require(PACKAGE.equals(current.packageName()) && PACKAGE.equals(candidate.packageName()));
        require(!current.development() && !candidate.development());
        require(PIN.equals(current.signer()) && PIN.equals(candidate.signer()));
        require(candidate.code() == release.code() && candidate.code() > current.code());
        require(release.version().equals(candidate.version()) && newer(release.version(), current.version()));
        require(candidate.targetSdk() >= current.targetSdk());
        require(current.permissions().containsAll(candidate.permissions()));
    }

    private static boolean newer(String candidate, String installed) {
        if (installed == null || !installed.matches("[0-9]{1,10}([.][0-9]{1,10}){2}")) return false;
        String[] next = candidate.split("[.]");
        String[] previous = installed.split("[.]");
        for (int i = 0; i < previous.length; i++) {
            long difference = Long.parseLong(next[i]) - Long.parseLong(previous[i]);
            if (difference != 0) return difference > 0;
        }
        return false;
    }

    /** Hash the exact bytes written to the Android session, including a check for appended data. */
    static void copy(InputStream input, OutputStream output, UpdateRelease release) throws IOException {
        ReleaseMetadata.validate(release);
        MessageDigest digest = sha256();
        byte[] buffer = new byte[64 * 1024];
        long remaining = release.size();
        while (remaining > 0) {
            if (Thread.currentThread().isInterrupted()) throw new IOException("Update interrupted");
            int count = input.read(buffer, 0, (int) Math.min(remaining, buffer.length));
            require(count > 0);
            output.write(buffer, 0, count);
            digest.update(buffer, 0, count);
            remaining -= count;
        }
        require(input.read() == -1 && hex(digest.digest()).equals(release.sha256()));
    }

    private static MessageDigest sha256() throws IOException {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException missing) {
            throw new IOException("SHA-256 unavailable", missing);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder text = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            text.append(Character.forDigit((value & 0xff) >>> 4, 16));
            text.append(Character.forDigit(value & 15, 16));
        }
        return text.toString();
    }

    static void require(boolean condition) throws IOException {
        if (!condition) throw new IOException("Update verification failed");
    }
}
