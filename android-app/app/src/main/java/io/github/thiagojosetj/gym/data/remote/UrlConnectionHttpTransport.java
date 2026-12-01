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
 * non-HTTPS URLs before opening any socket (docs/SYNC.md §9, ADR-0046).
 */
public final class UrlConnectionHttpTransport implements HttpTransport {

    private static final int CONNECT_TIMEOUT_MS = 15_000;
    private static final int READ_TIMEOUT_MS = 30_000;

    private final boolean allowCleartextInTests;

    public UrlConnectionHttpTransport() {
        this(BuildConfig.DEBUG);
    }

    public UrlConnectionHttpTransport(boolean allowCleartextInTests) {
        this.allowCleartextInTests = allowCleartextInTests;
    }

    @Override
    public HttpResponse execute(HttpRequest request) throws IOException {
        URI uri = URI.create(request.url);
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"https".equals(scheme) && !(allowCleartextInTests && "http".equals(scheme))) {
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
            InputStream stream = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String body = stream == null ? "" : readUtf8(stream);
            return new HttpResponse(status, body);
        } finally {
            conn.disconnect();
        }
    }

    private static String readUtf8(InputStream stream) throws IOException {
        try (InputStream in = stream; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int read;
            while ((read = in.read(buf)) != -1) {
                out.write(buf, 0, read);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
