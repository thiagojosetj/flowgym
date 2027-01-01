import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;

/** CI guard for the packaged release manifest and the final APK. Run from android-app. */
final class CheckReleasePrivacy {
    private static final String ANDROID = "http://schemas.android.com/apk/res/android";

    private static final String PACKAGE = "io.github.thiagojosetj.flowgym";
    private static final Set<String> PERMISSIONS = Set.of(
            "android.permission.FOREGROUND_SERVICE", "android.permission.FOREGROUND_SERVICE_HEALTH",
            "android.permission.HIGH_SAMPLING_RATE_SENSORS", "android.permission.POST_NOTIFICATIONS",
            "android.permission.RECEIVE_BOOT_COMPLETED", "android.permission.VIBRATE",
            "android.permission.WAKE_LOCK", "android.permission.INTERNET",
            "android.permission.ACCESS_NETWORK_STATE", "android.permission.REQUEST_INSTALL_PACKAGES",
            "android.permission.UPDATE_PACKAGES_WITHOUT_USER_ACTION",
            PACKAGE + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION");

    // The backup document picker uses android.net.Uri without opening a network connection.
    private static final Pattern NETWORK = Pattern.compile(
            "\\b(?:java\\.net\\.|javax\\.net\\.|android\\.net\\.(?!Uri\\b)|android\\.webkit\\."
            + "|android\\.app\\.DownloadManager\\b|okhttp3\\.|retrofit2\\.|org\\.apache\\.http\\."
            + "|com\\.android\\.volley\\.|org\\.chromium\\.net\\.|openConnection\\s*\\(|openStream\\s*\\()");
    private static final Path UPDATE = Path.of("app/src/main/java/io/github/thiagojosetj/gym/update");

    /** Source boundary complements the permission checks: INTERNET applies to the entire app. */
    static void checkSources() throws Exception {
        for (String module : List.of("app", "domain")) {
            try (var files = Files.walk(Path.of(module, "src/main"))) {
                for (Path source : files.filter(f -> f.toString().endsWith(".java")
                        || f.toString().endsWith(".kt")).toList()) {
                    String code = Files.readString(source).replaceAll("\\s*\\.\\s*", ".");
                    if (source.startsWith(UPDATE) && code.contains("http://")) {
                        throw new IllegalStateException("Cleartext update URL: " + source);
                    }
                    if (source.equals(UPDATE.resolve("UpdateClient.java"))) {
                        // The transport has no access to workout repositories and only reads via HTTPS.
                        if (!code.contains("javax.net.ssl.HttpsURLConnection")
                                || code.contains(".gym.data.") || code.contains(".gym.domain.")
                                || Pattern.compile("\\b(?:getOutputStream|setDoOutput)\\s*\\(").matcher(code).find()) {
                            throw new IllegalStateException("Unexpected update client dependency or upload");
                        }
                        code = code.replaceAll("\\bjava\\.net\\.(CookieHandler|URI|URISyntaxException|URL)\\b"
                                + "|javax\\.net\\.ssl\\.HttpsURLConnection\\b|\\bandroid\\.net\\.Network\\b"
                                + "|\\burl\\.openConnection\\(\\)|\\bnetwork\\.openConnection\\(url\\)", "");
                    } else if (source.equals(UPDATE.resolve("UpdateJobService.java"))) {
                        code = code.replaceAll("\\bandroid\\.net\\.(ConnectivityManager|Network|NetworkCapabilities"
                                + "|NetworkInfo|NetworkRequest)\\b", "");
                    }
                    if (NETWORK.matcher(code).find()) {
                        throw new IllegalStateException("Unexpected network API: " + source);
                    }
                }
            }
        }
    }

    public static void main(String[] args) throws Exception {
        Path manifest = Path.of("app/build/intermediates/packaged_manifests/release",
                "processReleaseManifestForPackage/AndroidManifest.xml");
        Path apk = Path.of("app/build/outputs/apk/release/app-release-unsigned.apk");
        checkSources();
        checkManifest(manifest.toFile());
        String exe = File.separatorChar == '\\' ? "aapt2.exe" : "aapt2";
        Path aapt = Path.of(System.getenv("ANDROID_HOME"), "build-tools", "37.0.0", exe);
        String permissions = dump(aapt, apk, "permissions");
        if (permissions.lines().noneMatch(("package: " + PACKAGE)::equals)) {
            throw new IllegalStateException("Unexpected APK package");
        }
        Set<String> expected = new HashSet<>(PERMISSIONS);
        for (String line : permissions.lines().filter(s -> s.startsWith("uses-permission")).toList()) {
            String name = line.replaceFirst("^uses-permission: name='([^']+)'$", "$1");
            if (!expected.remove(name)) throw new IllegalStateException("Unexpected APK permission: " + line);
        }
        if (!expected.isEmpty()) throw new IllegalStateException("Missing APK permissions: " + expected);

        String badging = dump(aapt, apk, "badging");
        if (badging.lines().noneMatch("application-label:'FlowGym'"::equals)
                || badging.lines().noneMatch(line -> line.startsWith(
                        "package: name='io.github.thiagojosetj.flowgym' "))) {
            throw new IllegalStateException("Unexpected release identity");
        }

        XmlNode manifestTree = parseXml(dump(aapt, apk, "xmltree", "AndroidManifest.xml"));
        if (!"manifest".equals(manifestTree.name)) {
            throw new IllegalStateException("Expected compiled Android manifest");
        }
        XmlNode application = child(manifestTree, "application");
        if (!"false".equals(application.attributes.get(ANDROID + ":usesCleartextTraffic"))
                || application.attributes.containsKey(ANDROID + ":networkSecurityConfig")
                || !"true".equals(application.attributes.get(ANDROID + ":allowBackup"))
                || application.attributes.containsKey(ANDROID + ":backupAgent")
                || (application.attributes.containsKey(ANDROID + ":debuggable")
                    && !"false".equals(application.attributes.get(ANDROID + ":debuggable")))) {
            throw new IllegalStateException("Unexpected compiled APK application policy");
        }
        String resources = dump(aapt, apk, "resources");
        for (String path : xmlFiles(resources, reference(application, "fullBackupContent"),
                "xml/backup_rules")) {
            checkLegacyXml(dump(aapt, apk, "xmltree", path));
        }
        for (String path : xmlFiles(resources, reference(application, "dataExtractionRules"),
                "xml/data_extraction_rules")) {
            checkModernXml(dump(aapt, apk, "xmltree", path));
        }
        System.out.println("Update-only network boundary, APK permissions and compiled backup policies verified.");
    }

    private static String dump(Path aapt, Path apk, String kind, String... files) throws Exception {
        List<String> args = new ArrayList<>(List.of(aapt.toString(), "dump", kind, apk.toString()));
        for (String file : files) {
            args.add("--file");
            args.add(file);
        }
        Process command = new ProcessBuilder(args).redirectErrorStream(true).start();
        String output = new String(command.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (command.waitFor() != 0) {
            throw new IllegalStateException("AAPT2 dump failed for " + kind);
        }
        return output;
    }

    private static String reference(XmlNode app, String attribute) {
        String value = app.attributes.get(ANDROID + ":" + attribute);
        if (value == null || !value.matches("@0x[0-9a-fA-F]{8}")) {
            throw new IllegalStateException("Expected compiled resource ID for " + attribute);
        }
        return value.substring(1);
    }

    /** Resolve IDs rather than infer filenames: release resource shrinking renames XML files. */
    static List<String> xmlFiles(String resources, String id, String expectedName) {
        Pattern resource = Pattern.compile("resource (0x[0-9a-fA-F]+) (\\S+)(?: .*)?");
        Pattern xmlFile = Pattern.compile("\\(([^)]*)\\) \\(file\\) (\\S+) type=XML");
        List<String> files = new ArrayList<>();
        Set<String> configurations = new HashSet<>();
        boolean found = false;
        boolean reading = false;
        for (String line : resources.split("\\R")) {
            String text = line.strip();
            var entry = resource.matcher(text);
            if (entry.matches()) {
                if (reading) break;
                reading = id.equalsIgnoreCase(entry.group(1));
                if (reading) {
                    found = true;
                    if (!expectedName.equals(entry.group(2))) {
                        throw new IllegalStateException("Unexpected resource for " + expectedName);
                    }
                }
            } else if (reading && !text.isEmpty()) {
                if (text.startsWith("type ") || text.startsWith("Package ")) break;
                var file = xmlFile.matcher(text);
                if (!file.matches() || !configurations.add(file.group(1))) {
                    throw new IllegalStateException("Unverified resource variant for " + expectedName);
                }
                files.add(file.group(2));
            }
        }
        if (!found || !configurations.contains("")) {
            throw new IllegalStateException("Missing compiled default XML for " + expectedName);
        }
        return files;
    }

    private static final class XmlNode {
        final String name;
        final int indent;
        final Map<String, String> attributes = new HashMap<>();
        final List<XmlNode> children = new ArrayList<>();

        XmlNode(String name, int indent) {
            this.name = name;
            this.indent = indent;
        }
    }

    /** AAPT2's XML tree includes nesting by indentation, typed attributes and resource IDs. */
    private static XmlNode parseXml(String dump) {
        Pattern element = Pattern.compile("E: (\\S+) \\(line=\\d+\\)");
        Pattern attribute = Pattern.compile("A: (\\S+?)=(.*)");
        List<XmlNode> stack = new ArrayList<>();
        XmlNode root = null;
        for (String line : dump.split("\\R")) {
            String text = line.strip();
            if (text.isEmpty() || text.startsWith("N: ")) continue;
            int indent = line.indexOf(text);
            var tag = element.matcher(text);
            var attr = attribute.matcher(text);
            if (tag.matches()) {
                while (!stack.isEmpty() && stack.getLast().indent >= indent) {
                    stack.removeLast();
                }
                XmlNode node = new XmlNode(tag.group(1), indent);
                if (stack.isEmpty()) {
                    if (root != null) throw new IllegalStateException("Multiple XML roots");
                    root = node;
                } else {
                    stack.getLast().children.add(node);
                }
                stack.add(node);
            } else if (attr.matches() && !stack.isEmpty() && indent > stack.getLast().indent) {
                String name = attr.group(1).replaceFirst("\\(0x[0-9a-fA-F]+\\)$", "");
                if (stack.getLast().attributes.put(name, attr.group(2)) != null) {
                    throw new IllegalStateException("Duplicate compiled XML attribute: " + name);
                }
            } else {
                throw new IllegalStateException("Unrecognized compiled XML tree line");
            }
        }
        if (root == null) throw new IllegalStateException("Missing compiled XML root");
        return root;
    }

    private static XmlNode child(XmlNode parent, String name) {
        List<XmlNode> matches = parent.children.stream().filter(node -> node.name.equals(name)).toList();
        if (matches.size() != 1) throw new IllegalStateException("Expected one " + name);
        return matches.getFirst();
    }

    private static final Set<String> TRANSFER_DOMAINS = Set.of("database", "sharedpref");
    private static final Set<String> LOCAL_UPDATE_FILES = Set.of("automatic_updates.xml", "update_install.xml");
    private static final Set<String> CLOUD_DOMAINS = Set.of("root", "file", "database", "sharedpref",
            "external", "device_root", "device_file", "device_database", "device_sharedpref");

    static void checkLegacyXml(String dump) {
        XmlNode root = parseXml(dump);
        requireSection(root, "full-backup-content", Map.of());
        checkRules(root, "include", TRANSFER_DOMAINS, true);
    }

    static void checkModernXml(String dump) {
        XmlNode root = parseXml(dump);
        requireSection(root, "data-extraction-rules", Map.of());
        if (root.children.size() != 2) throw new IllegalStateException("Unexpected backup section");
        XmlNode cloud = child(root, "cloud-backup");
        XmlNode transfer = child(root, "device-transfer");
        requireSection(cloud, "cloud-backup", Map.of("disableIfNoEncryptionCapabilities", "true"));
        requireSection(transfer, "device-transfer", Map.of());
        checkRules(cloud, "exclude", CLOUD_DOMAINS, false);
        checkRules(transfer, "include", TRANSFER_DOMAINS, false);
    }

    private static void requireSection(XmlNode node, String name, Map<String, String> attrs) {
        if (!name.equals(node.name) || !attrs.equals(node.attributes)) {
            throw new IllegalStateException("Unexpected compiled backup section: " + name);
        }
    }

    private static void checkRules(XmlNode section, String rule, Set<String> domains, boolean legacy) {
        Set<String> remaining = new HashSet<>(domains);
        Set<String> localOnly = new HashSet<>();
        if (rule.equals("include")) localOnly.addAll(LOCAL_UPDATE_FILES);
        for (XmlNode node : section.children) {
            if (node.name.equals("exclude") && rule.equals("include")) {
                String path = localOnly.stream().filter(p -> quoted(p).equals(node.attributes.get("path")))
                        .findFirst().orElseThrow(() -> new IllegalStateException("Unexpected transfer exclusion"));
                requireSection(node, "exclude", Map.of("domain", quoted("sharedpref"), "path", quoted(path)));
                if (!node.children.isEmpty()) throw new IllegalStateException("Nested transfer exclusion");
                localOnly.remove(path);
                continue;
            }
            String domain = remaining.stream().filter(d -> quoted(d).equals(node.attributes.get("domain")))
                    .findFirst().orElseThrow(() -> new IllegalStateException("Unexpected backup domain"));
            Map<String, String> expected = new HashMap<>(Map.of("domain", quoted(domain), "path", quoted(".")));
            if (legacy) expected.put("requireFlags", quoted("deviceToDeviceTransfer"));
            if (!rule.equals(node.name) || !expected.equals(node.attributes) || !node.children.isEmpty()) {
                throw new IllegalStateException("Unexpected compiled backup rule for " + domain);
            }
            remaining.remove(domain);
        }
        if (!localOnly.isEmpty()) throw new IllegalStateException("Missing update exclusions: " + localOnly);
        if (!remaining.isEmpty()) throw new IllegalStateException("Missing compiled backup rules: " + remaining);
    }

    private static String quoted(String value) {
        return "\"" + value + "\" (Raw: \"" + value + "\")";
    }

    static void checkManifest(File file) throws Exception {
        var factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        var document = factory.newDocumentBuilder().parse(file);
        var apps = document.getElementsByTagName("application");
        if (apps.getLength() != 1) throw new IllegalStateException("Expected one application");
        Element app = (Element) apps.item(0);
        var expected = Map.of("usesCleartextTraffic", "false", "allowBackup", "true", "fullBackupContent", "@xml/backup_rules",
                "dataExtractionRules", "@xml/data_extraction_rules");
        for (var rule : expected.entrySet()) {
            if (!rule.getValue().equals(app.getAttributeNS(ANDROID, rule.getKey()))) {
                throw new IllegalStateException("Unexpected Android policy: " + rule.getKey());
            }
        }
        if (app.hasAttributeNS(ANDROID, "networkSecurityConfig")
                || app.hasAttributeNS(ANDROID, "backupAgent")
                || "true".equals(app.getAttributeNS(ANDROID, "debuggable"))) {
            throw new IllegalStateException("Unexpected backup agent or debuggable release");
        }
        Set<String> remaining = new HashSet<>(PERMISSIONS);
        for (String tag : List.of("uses-permission", "uses-permission-sdk-23", "uses-permission-sdk-m")) {
            var permissions = document.getElementsByTagName(tag);
            for (int i = 0; i < permissions.getLength(); i++) {
                Element permission = (Element) permissions.item(i);
                String name = permission.getAttributeNS(ANDROID, "name");
                if (!tag.equals("uses-permission") || !remaining.remove(name)
                        || permission.hasAttributeNS(ANDROID, "maxSdkVersion")) {
                    throw new IllegalStateException("Unexpected manifest permission: " + name);
                }
            }
        }
        if (!remaining.isEmpty()) throw new IllegalStateException("Missing permissions: " + remaining);
        for (String type : List.of("activity", "activity-alias", "receiver", "service", "provider")) {
            var components = app.getElementsByTagName(type);
            for (int i = 0; i < components.getLength(); i++) {
                Element component = (Element) components.item(i);
                String name = component.getAttributeNS(ANDROID, "name");
                boolean launcher = type.equals("activity") && name.equals("io.github.thiagojosetj.gym.ui.MainActivity");
                boolean profiler = type.equals("receiver") && name.equals("androidx.profileinstaller.ProfileInstallReceiver")
                        && "android.permission.DUMP".equals(component.getAttributeNS(ANDROID, "permission"));
                if (!Boolean.toString(launcher || profiler).equals(component.getAttributeNS(ANDROID, "exported"))) {
                    throw new IllegalStateException("Unexpected visibility for " + name);
                }
            }
        }
    }
}
