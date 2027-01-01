package io.github.thiagojosetj.gym.update;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;

import io.github.thiagojosetj.gym.update.ApkChecks.Identity;

public class ApkChecksTest {
    private static final String PACKAGE = "io.github.thiagojosetj.flowgym";
    private static final String SIGNER = "9f15544fca484d8a8666698e8a6e0f8bf82cfe24e822b987627eaf9416117048";
    private static final String ABC = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final UpdateRelease RELEASE = new UpdateRelease("0.10.0", 11, 3, ABC,
            "https://github.com/thiagojosetj/flowgym/releases/download/v0.10.0/FlowGym.apk");
    private static final Identity INSTALLED = identity(PACKAGE, "0.9.1", 10, false, SIGNER);
    private static final Identity NEXT = identity(PACKAGE, "0.10.0", 11, false, SIGNER);

    @Rule public TemporaryFolder folder = new TemporaryFolder();

    private static Identity identity(String name, String version, int code, boolean debug, String signer) {
        return new Identity(name, version, code, 37, debug, signer, Collections.emptyList());
    }

    @Test public void signedReplacementNeedsTheOfficialInstallationAndBothVersionFields() throws IOException {
        ApkChecks.verify(INSTALLED, NEXT, RELEASE);
        for (Identity bad : new Identity[]{
                identity(PACKAGE + ".debug", "0.10.0", 11, false, SIGNER),
                identity(PACKAGE, "0.10.0", 11, true, SIGNER),
                identity(PACKAGE, "0.10.0", 11, false, ABC),
                identity(PACKAGE, "0.10.1", 11, false, SIGNER),
                identity(PACKAGE, "0.10.0", 12, false, SIGNER),
                new Identity(PACKAGE, "0.10.0", 11, 36, false, SIGNER, Collections.emptyList()),
                new Identity(PACKAGE, "0.10.0", 11, 37, false, SIGNER,
                        Collections.singletonList("android.permission.READ_CONTACTS"))}) {
            assertThrows(IOException.class, () -> ApkChecks.verify(INSTALLED, bad, RELEASE));
        }
        for (Identity bad : new Identity[]{
                identity(PACKAGE + ".debug", "0.9.1", 10, false, SIGNER),
                identity(PACKAGE, "0.9.1", 10, true, SIGNER),
                identity(PACKAGE, "0.9.1", 10, false, ABC),
                identity(PACKAGE, "0.9.1", 11, false, SIGNER),
                identity(PACKAGE, "0.10.0", 10, false, SIGNER),
                identity(PACKAGE, "0.10.1", 10, false, SIGNER)}) {
            assertThrows(IOException.class, () -> ApkChecks.verify(bad, NEXT, RELEASE));
        }
    }

    @Test public void exactBytesAreCheckedAgainAsTheyAreCopied() throws IOException {
        File file = folder.newFile("synthetic.apk");
        byte[] original = "abc".getBytes(StandardCharsets.UTF_8);
        Files.write(file.toPath(), original);
        assertArrayEquals(original, copy(file, RELEASE));
        for (String changed : new String[]{"ab", "abcd", "abd"}) {
            Files.write(file.toPath(), changed.getBytes(StandardCharsets.UTF_8));
            assertThrows(IOException.class, () -> copy(file, RELEASE));
        }
        Files.write(file.toPath(), original);
        UpdateRelease uppercase = new UpdateRelease(RELEASE.version(), RELEASE.code(), RELEASE.size(),
                ABC.toUpperCase(java.util.Locale.ROOT), RELEASE.url());
        assertThrows(IOException.class, () -> copy(file, uppercase));
    }

    private static byte[] copy(File file, UpdateRelease release) throws IOException {
        ByteArrayOutputStream target = new ByteArrayOutputStream();
        try (FileInputStream input = new FileInputStream(file)) {
            ApkChecks.copy(input, target, release);
        }
        return target.toByteArray();
    }
}
