package io.github.thiagojosetj.gym.update;

import android.net.Network;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.InterruptedIOException;
import java.io.Reader;
import java.net.CookieHandler;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.regex.Pattern;

import javax.net.ssl.HttpsURLConnection;

/** Blocking calls for a background executor. No account, device identifier or workout data. */
public final class UpdateClient {
    private static final String LATEST = "https://api.github.com/repos/thiagojosetj/flowgym/releases/latest";
    private static final int MAX_JSON = 256 * 1024;
    private static final long TIMEOUT_NANOS = 120_000_000_000L;
    // Numeric GitHub repository id, then the release asset UUID. Never follow arbitrary GitHub links.
    private static final Pattern ASSET = Pattern.compile(
            "/github-production-release-asset/1383733685/[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}");

    interface Connections {
        HttpsURLConnection open(URL url) throws IOException;
    }

    private final Connections connections;

    public UpdateClient() {
        this(url -> (HttpsURLConnection) url.openConnection());
    }

    // Keep every hop on the job's network even if Android switches the default to mobile data.
    static UpdateClient onNetwork(Network network) {
        if (network == null) throw new IllegalArgumentException("Missing job network");
        return new UpdateClient(url -> (HttpsURLConnection) network.openConnection(url));
    }

    UpdateClient(Connections connections) {
        this.connections = connections;
    }

    public UpdateRelease latest() throws IOException {
        long start = System.nanoTime();
        try {
            HttpsURLConnection connection = open(new URL(LATEST), "application/vnd.github+json", start);
            try {
                if (connection.getResponseCode() != 200) throw new IOException();
                checkActive(start);
                long declared = checkBody(connection, MAX_JSON, false);
                try (InputStream input = connection.getInputStream()) {
                    byte[] bytes = new byte[MAX_JSON + 1];
                    int count = 0;
                    while (true) {
                        checkActive(start);
                        int read = input.read(bytes, count, bytes.length - count);
                        if (read < 0) break;
                        if (read == 0 || read > MAX_JSON - count) throw new IOException();
                        count += read;
                    }
                    checkActive(start);
                    if (declared != -1 && count != declared) throw new IOException();
                    Reader text = new InputStreamReader(new ByteArrayInputStream(bytes, 0, count),
                            StandardCharsets.UTF_8.newDecoder());
                    UpdateRelease result = ReleaseMetadata.parse(text);
                    checkActive(start);
                    return result;
                }
            } finally {
                connection.disconnect();
            }
        } catch (IOException | RuntimeException failure) {
            throw unavailable();
        }
    }

    /** Only the verified file leaves this method. Its caller owns deletion after checking/installing. */
    public File download(File cacheDir, UpdateRelease release) throws IOException {
        long start = System.nanoTime();
        ReleaseMetadata.validate(release);
        checkActive(start);
        if (cacheDir == null || !cacheDir.isDirectory()) throw new IOException("Cache unavailable");
        File temp = File.createTempFile("flowgym-", ".apk", cacheDir);
        boolean success = false;
        try {
            URL url = new URL(release.url());
            for (int hop = 0; hop <= 1; hop++) {
                HttpsURLConnection connection = open(url, "application/octet-stream", start);
                try {
                    int status = connection.getResponseCode();
                    checkActive(start);
                    if (status == 302 && hop == 0) {
                        url = assetUrl(connection.getHeaderField("Location"));
                        continue;
                    }
                    if (status != 200) throw new IOException();
                    checkBody(connection, release.size(), true);
                    copy(connection, temp, release, start);
                    break;
                } finally {
                    connection.disconnect();
                }
            }
            checkActive(start);
            success = true;
            return temp;
        } catch (IOException | RuntimeException | URISyntaxException failure) {
            // A platform exception can include a temporary, signed query. Never log or relay it.
            throw unavailable();
        } finally {
            if (!success) Files.deleteIfExists(temp.toPath());
        }
    }

    private HttpsURLConnection open(URL url, String accept, long start) throws IOException {
        checkActive(start);
        // HttpsURLConnection consults the process-wide handler independently of the web UI.
        // Fail closed if a future integration adds shared cookies. Never change global settings.
        if (CookieHandler.getDefault() != null) throw new IOException();
        HttpsURLConnection connection = connections.open(url);
        connection.setInstanceFollowRedirects(false);
        connection.setUseCaches(false);
        connection.setConnectTimeout(7_000);
        connection.setReadTimeout(10_000);
        connection.setRequestProperty("User-Agent", "FlowGym");
        connection.setRequestProperty("Accept", accept);
        connection.setRequestProperty("Accept-Encoding", "identity");
        return connection;
    }

    private static URL assetUrl(String location) throws URISyntaxException, IOException {
        if (location == null) throw new IOException();
        URI uri = new URI(location);
        if (!"https".equals(uri.getScheme())
                || !"release-assets.githubusercontent.com".equals(uri.getRawAuthority())
                || !ASSET.matcher(uri.getRawPath()).matches()
                || uri.getRawQuery() == null || uri.getRawQuery().isEmpty() || uri.getRawFragment() != null) {
            throw new IOException();
        }
        return uri.toURL();
    }

    private static long checkBody(HttpsURLConnection connection, long limit, boolean exact) throws IOException {
        String encoding = connection.getHeaderField("Content-Encoding");
        if (encoding != null && !"identity".equalsIgnoreCase(encoding)) throw new IOException();
        String length = connection.getHeaderField("Content-Length");
        if (length != null) {
            if (!length.matches("[1-9][0-9]{0,17}")) throw new IOException();
            long bytes = Long.parseLong(length);
            if (bytes > limit || (exact && bytes != limit)) throw new IOException();
            return bytes;
        }
        return -1;
    }

    private static void copy(HttpsURLConnection connection, File file, UpdateRelease release, long start)
            throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IOException();
        }
        try (InputStream input = connection.getInputStream();
             FileOutputStream output = new FileOutputStream(file)) {
            long remaining = release.size();
            byte[] buffer = new byte[32 * 1024];
            while (remaining > 0) {
                checkActive(start);
                int count = input.read(buffer, 0, (int) Math.min(buffer.length, remaining));
                checkActive(start);
                if (count <= 0 || count > remaining) throw new IOException();
                digest.update(buffer, 0, count);
                output.write(buffer, 0, count);
                remaining -= count;
            }
            if (input.read() != -1) throw new IOException();
        }
        StringBuilder hash = new StringBuilder();
        for (byte b : digest.digest()) {
            hash.append(Character.forDigit((b & 255) >>> 4, 16));
            hash.append(Character.forDigit(b & 15, 16));
        }
        if (!hash.toString().equals(release.sha256())) throw new IOException();
    }

    private static void checkActive(long start) throws IOException {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
        if (System.nanoTime() - start > TIMEOUT_NANOS) throw new IOException();
    }

    private static IOException unavailable() {
        return Thread.currentThread().isInterrupted() ? new InterruptedIOException()
                : new IOException("Update unavailable");
    }
}
