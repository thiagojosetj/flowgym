package io.github.thiagojosetj.gym.update;

import android.util.JsonReader;
import android.util.JsonToken;

import java.io.IOException;
import java.io.Reader;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only consume stable public releases of the app. Never display release notes or arbitrary links. */
final class ReleaseMetadata {
    static final long MAX_APK_BYTES = 50L * 1024 * 1024;
    private static final String APK = "FlowGym.apk";
    private static final String DOWNLOAD = "https://github.com/thiagojosetj/flowgym/releases/download/v";
    private static final Pattern VERSION = Pattern.compile("0\\.10\\.(0|[1-9][0-9]{0,9})");
    private static final Pattern HASH = Pattern.compile("[0-9a-f]{64}");

    private ReleaseMetadata() {}

    static void validate(UpdateRelease release) throws IOException {
        require(release != null && release.version() != null && release.sha256() != null);
        require(release.code() == codeFor(release.version()));
        require(release.size() > 0 && release.size() <= MAX_APK_BYTES);
        require(HASH.matcher(release.sha256()).matches());
        require((DOWNLOAD + release.version() + "/" + APK).equals(release.url()));
    }

    private static int codeFor(String version) throws IOException {
        Matcher match = VERSION.matcher(version);
        require(match.matches());
        long code = 11 + Long.parseLong(match.group(1));
        require(code <= 2_100_000_000);
        return (int) code;
    }

    static UpdateRelease parse(Reader input) throws IOException {
        try (JsonReader json = new JsonReader(input)) {
            String tag = null;
            Asset apk = null;
            Set<String> fields = new HashSet<>();
            json.beginObject();
            while (json.hasNext()) {
                String key = json.nextName();
                require(fields.add(key));
                switch (key) {
                    case "tag_name": tag = text(json); break;
                    case "draft":
                    case "prerelease":
                        require(json.peek() == JsonToken.BOOLEAN && !json.nextBoolean());
                        break;
                    case "assets":
                        json.beginArray();
                        while (json.hasNext()) {
                            Asset asset = readAsset(json);
                            if (APK.equals(asset.name())) {
                                require(apk == null);
                                apk = asset;
                            }
                        }
                        json.endArray();
                        break;
                    default: json.skipValue();
                }
            }
            json.endObject();
            require(json.peek() == JsonToken.END_DOCUMENT);
            require(fields.contains("draft") && fields.contains("prerelease"));
            require(tag != null && tag.startsWith("v") && apk != null);
            require("uploaded".equals(apk.state()) && apk.digest() != null && apk.digest().startsWith("sha256:"));
            String version = tag.substring(1);
            UpdateRelease release = new UpdateRelease(version, codeFor(version), apk.size(),
                    apk.digest().substring("sha256:".length()), apk.url());
            validate(release);
            return release;
        }
    }

    private record Asset(String name, String state, long size, String digest, String url) {}

    private static Asset readAsset(JsonReader json) throws IOException {
        String name = null;
        String state = null;
        String digest = null;
        String url = null;
        long size = -1;
        Set<String> fields = new HashSet<>();
        json.beginObject();
        while (json.hasNext()) {
            String key = json.nextName();
            require(fields.add(key));
            switch (key) {
                case "name": name = text(json); break;
                case "state": state = text(json); break;
                case "browser_download_url": url = text(json); break;
                case "digest":
                    if (json.peek() == JsonToken.NULL) json.nextNull();
                    else digest = text(json);
                    break;
                case "size":
                    require(json.peek() == JsonToken.NUMBER);
                    String number = json.nextString();
                    require(number.matches("0|[1-9][0-9]{0,17}"));
                    size = Long.parseLong(number);
                    break;
                default: json.skipValue();
            }
        }
        json.endObject();
        require(name != null);
        return new Asset(name, state, size, digest, url);
    }

    private static String text(JsonReader json) throws IOException {
        require(json.peek() == JsonToken.STRING);
        return json.nextString();
    }

    private static void require(boolean valid) throws IOException {
        if (!valid) throw new IOException("Invalid update metadata");
    }
}
