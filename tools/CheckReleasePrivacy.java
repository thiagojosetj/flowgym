import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;

/** CI guard for the packaged release manifest and the final APK. Run from android-app. */
final class CheckReleasePrivacy {
    private static final String ANDROID = "http://schemas.android.com/apk/res/android";

    public static void main(String[] args) throws Exception {
        Path manifest = Path.of("app/build/intermediates/packaged_manifests/release",
                "processReleaseManifestForPackage/AndroidManifest.xml");
        Path apk = Path.of("app/build/outputs/apk/release/app-release-unsigned.apk");
        checkManifest(manifest.toFile());
        String exe = File.separatorChar == '\\' ? "aapt2.exe" : "aapt2";
        Path aapt = Path.of(System.getenv("ANDROID_HOME"), "build-tools", "37.0.0", exe);
        Process command = new ProcessBuilder(aapt.toString(), "dump", "permissions", apk.toString())
                .redirectErrorStream(true).start();
        String output = new String(command.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (command.waitFor() != 0 || !output.contains("package: io.github.thiagojosetj.flowgym")
                || !output.contains("android.permission.FOREGROUND_SERVICE")
                || output.contains("android.permission.INTERNET")) {
            throw new IllegalStateException("Could not verify the offline APK permissions");
        }
        System.out.println("Offline APK permissions and backup policy references verified.");
    }

    static void checkManifest(File file) throws Exception {
        var factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        var document = factory.newDocumentBuilder().parse(file);
        var apps = document.getElementsByTagName("application");
        if (apps.getLength() != 1) throw new IllegalStateException("Expected one application");
        Element app = (Element) apps.item(0);
        var expected = Map.of("allowBackup", "true", "fullBackupContent", "@xml/backup_rules",
                "dataExtractionRules", "@xml/data_extraction_rules");
        for (var rule : expected.entrySet()) {
            if (!rule.getValue().equals(app.getAttributeNS(ANDROID, rule.getKey()))) {
                throw new IllegalStateException("Unexpected Android policy: " + rule.getKey());
            }
        }
        if (app.hasAttributeNS(ANDROID, "backupAgent")
                || "true".equals(app.getAttributeNS(ANDROID, "debuggable"))) {
            throw new IllegalStateException("Unexpected backup agent or debuggable release");
        }
        for (String tag : List.of("uses-permission", "uses-permission-sdk-23", "uses-permission-sdk-m")) {
            var permissions = document.getElementsByTagName(tag);
            for (int i = 0; i < permissions.getLength(); i++) {
                if ("android.permission.INTERNET".equals(
                        ((Element) permissions.item(i)).getAttributeNS(ANDROID, "name"))) {
                    throw new IllegalStateException("Unexpected Internet permission");
                }
            }
        }
    }
}
