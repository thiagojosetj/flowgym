package io.github.thiagojosetj.gym.data.remote;

import androidx.annotation.Nullable;

import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Minimal HTTP transport abstraction so network calls use {@code HttpURLConnection} in production
 * and deterministic loopback/mock transports in tests without adding heavy third-party libraries
 * (ADR-0046).
 */
public interface HttpTransport {

    HttpResponse execute(HttpRequest request) throws IOException;

    final class HttpRequest {
        public final String method;
        public final String url;
        public final Map<String, String> headers;
        @Nullable
        public final String jsonBody;

        public HttpRequest(String method, String url, Map<String, String> headers, @Nullable String jsonBody) {
            this.method = method;
            this.url = url;
            this.headers = headers == null
                    ? Collections.emptyMap()
                    : Collections.unmodifiableMap(new LinkedHashMap<>(headers));
            this.jsonBody = jsonBody;
        }
    }

    final class HttpResponse {
        public final int statusCode;
        public final String body;

        public HttpResponse(int statusCode, String body) {
            this.statusCode = statusCode;
            this.body = body == null ? "" : body;
        }
    }
}
