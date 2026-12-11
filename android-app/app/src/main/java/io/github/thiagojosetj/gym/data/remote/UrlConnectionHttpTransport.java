package io.github.thiagojosetj.gym.data.remote;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;

import io.github.thiagojosetj.gym.BuildConfig;

/**
 * Production {@link HttpTransport} backed by {@link HttpURLConnection}. Release builds reject
 * non-HTTPS URLs before opening any socket (docs/SYNC.md §9, ADR-0046), debug cleartext is
 * restricted to loopback hosts, redirects are never followed, and response reads are byte-bounded.
 */
public final class UrlConnectionHttpTransport implements HttpTransport {

    public static final int DEFAULT_MAX_RESPONSE_BYTES = 8 * 1024 * 1024;
    private static final int CONNECT_TIMEOUT_MS = 15_000;
    private static final int READ_TIMEOUT_MS = 30_000;

    private final boolean allowCleartextInTests;
    private final int maxResponseBytes;

    public UrlConnectionHttpTransport() {
        this(BuildConfig.DEBUG, DEFAULT_MAX_RESPONSE_BYTES);
    }

    public UrlConnectionHttpTransport(boolean allowCleartextInTests) {
        this(allowCleartextInTests, DEFAULT_MAX_RESPONSE_BYTES);
    }

    public UrlConnectionHttpTransport(boolean allowCleartextInTests, int maxResponseBytes) {
        if (maxResponseBytes < 1024) {
            throw new IllegalArgumentException("maxResponseBytes must be >= 1024");
        }
        this.allowCleartextInTests = allowCleartextInTests;
        this.maxResponseBytes = maxResponseBytes;
    }

    @Override
    public HttpResponse execute(HttpRequest request) throws IOException {
        URI uri = URI.create(request.url);
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if ("https".equals(scheme)) {
            // Allowed everywhere.
        } else if (allowCleartextInTests && "http".equals(scheme)) {
            if (!isLoopbackHost(uri.getHost())) {
                throw new IOException("Refusing cleartext HTTP to non-loopback host: " + uri.getHost());
            }
        } else {
            throw new IOException("Refusing insecure URL scheme: " + scheme);
        }

        URL url = uri.toURL();
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        try {
            conn.setRequestMethod(request.method);
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setUseCaches(false);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("Accept", "application/json");
            for (Map.Entry<String, String> entry : request.headers.entrySet()) {
                conn.setRequestProperty(entry.getKey(), entry.getValue());
            }

            if (request.jsonBody != null) {
                byte[] bytes = request.jsonBody.getBytes(StandardCharsets.UTF_8);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                conn.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream out = conn.getOutputStream()) {
                    out.write(bytes);
                }
            }

            int status = conn.getResponseCode();
            long declaredLength = conn.getContentLengthLong();
            if (declaredLength > maxResponseBytes) {
                throw new IOException("Response body exceeds max allowed size of "
                        + maxResponseBytes + " bytes.");
            }
            InputStream stream = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String body = stream == null ? "" : readUtf8Bounded(stream, maxResponseBytes);
            return new HttpResponse(status, body);
        } finally {
            conn.disconnect();
        }
    }

    static boolean isLoopbackHost(String host) {
        if (host == null) {
            return false;
        }
        String normalized = host.toLowerCase(Locale.ROOT);
        return "127.0.0.1".equals(normalized)
                || "localhost".equals(normalized)
                || "10.0.2.2".equals(normalized)
                || "::1".equals(normalized)
                || "[::1]".equals(normalized);
    }

    static String readUtf8Bounded(InputStream stream, int maxBytes) throws IOException {
        try (InputStream in = stream; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int total = 0;
            int read;
            while ((read = in.read(buf)) != -1) {
                total += read;
                if (total > maxBytes) {
                    throw new IOException("Response body exceeds max allowed size of "
                            + maxBytes + " bytes.");
                }
                out.write(buf, 0, read);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
