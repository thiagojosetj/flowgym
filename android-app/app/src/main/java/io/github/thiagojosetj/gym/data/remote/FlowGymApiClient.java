package io.github.thiagojosetj.gym.data.remote;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * REST API client for FlowGym accounts, synchronization, and authoritative catalog (ADR-0046).
 */
public final class FlowGymApiClient {

    public static final String DEFAULT_BASE_URL = "https://api.flowgym.app";

    public static final class AuthPayload {
        public final String accessToken;
        public final String refreshToken;
        public final long expiresAtMs;
        public final String userId;
        public final String email;
        @Nullable
        public final String displayName;

        public AuthPayload(String accessToken, String refreshToken, long expiresAtMs,
                           String userId, String email, @Nullable String displayName) {
            this.accessToken = accessToken;
            this.refreshToken = refreshToken;
            this.expiresAtMs = expiresAtMs;
            this.userId = userId;
            this.email = email;
            this.displayName = displayName;
        }
    }

    public static final class PushResultItem {
        public final String type;
        public final String id;
        public final String status;
        public final long serverVersion;
        @Nullable
        public final Instant serverUpdatedAt;
        @Nullable
        public final Long previousServerVersion;
        @Nullable
        public final PullRecord serverRecord;

        public PushResultItem(String type, String id, String status, long serverVersion,
                              @Nullable Instant serverUpdatedAt,
                              @Nullable Long previousServerVersion,
                              @Nullable PullRecord serverRecord) {
            this.type = type;
            this.id = id;
            this.status = status;
            this.serverVersion = serverVersion;
            this.serverUpdatedAt = serverUpdatedAt;
            this.previousServerVersion = previousServerVersion;
            this.serverRecord = serverRecord;
        }
    }

    public static final class PullRecord {
        public final String type;
        public final String id;
        public final long serverVersion;
        public final Instant updatedAt;
        public final boolean deleted;
        @Nullable
        public final JSONObject payload;

        public PullRecord(String type, String id, long serverVersion, Instant updatedAt,
                          boolean deleted, @Nullable JSONObject payload) {
            this.type = type;
            this.id = id;
            this.serverVersion = serverVersion;
            this.updatedAt = updatedAt;
            this.deleted = deleted;
            this.payload = payload;
        }
    }

    public static final class PullResponse {
        public final List<PullRecord> changes;
        public final long nextCursor;
        public final boolean hasMore;
        public final boolean resyncRequired;
        public final boolean fullSnapshot;

        public PullResponse(List<PullRecord> changes, long nextCursor, boolean hasMore,
                            boolean resyncRequired, boolean fullSnapshot) {
            this.changes = changes;
            this.nextCursor = nextCursor;
            this.hasMore = hasMore;
            this.resyncRequired = resyncRequired;
            this.fullSnapshot = fullSnapshot;
        }
    }

    public static final class CatalogResponse {
        public final int version;
        public final boolean upToDate;
        public final String checksum;
        @Nullable
        public final JSONObject catalog;

        public CatalogResponse(int version, boolean upToDate, String checksum,
                               @Nullable JSONObject catalog) {
            this.version = version;
            this.upToDate = upToDate;
            this.checksum = checksum;
            this.catalog = catalog;
        }
    }

    private final HttpTransport transport;

    public FlowGymApiClient(HttpTransport transport) {
        this.transport = transport;
    }

    public AuthPayload register(String baseUrl, String email, String password,
                                @Nullable String displayName, @Nullable String deviceLabel)
            throws IOException, ApiException {
        try {
            JSONObject body = new JSONObject();
            body.put("email", email);
            body.put("password", password);
            if (displayName != null && !displayName.trim().isEmpty()) {
                body.put("displayName", displayName.trim());
            }
            if (deviceLabel != null && !deviceLabel.trim().isEmpty()) {
                body.put("deviceLabel", deviceLabel.trim());
            }
            return parseAuth(postJson(normalizeBaseUrl(baseUrl) + "/api/v1/auth/register", null, body));
        } catch (JSONException e) {
            throw new IOException("Failed to build or parse register payload", e);
        }
    }

    public AuthPayload login(String baseUrl, String email, String password, @Nullable String deviceLabel)
            throws IOException, ApiException {
        try {
            JSONObject body = new JSONObject();
            body.put("email", email);
            body.put("password", password);
            if (deviceLabel != null && !deviceLabel.trim().isEmpty()) {
                body.put("deviceLabel", deviceLabel.trim());
            }
            return parseAuth(postJson(normalizeBaseUrl(baseUrl) + "/api/v1/auth/login", null, body));
        } catch (JSONException e) {
            throw new IOException("Failed to build or parse login payload", e);
        }
    }

    public AuthPayload loginWithGoogle(String baseUrl, String idToken, @Nullable String deviceLabel)
            throws IOException, ApiException {
        try {
            JSONObject body = new JSONObject();
            body.put("idToken", idToken);
            if (deviceLabel != null && !deviceLabel.trim().isEmpty()) {
                body.put("deviceLabel", deviceLabel.trim());
            }
            return parseAuth(postJson(normalizeBaseUrl(baseUrl) + "/api/v1/auth/google", null, body));
        } catch (JSONException e) {
            throw new IOException("Failed to build or parse Google login payload", e);
        }
    }

    public AuthPayload refresh(String baseUrl, String refreshToken, @Nullable String deviceLabel)
            throws IOException, ApiException {
        try {
            JSONObject body = new JSONObject();
            body.put("refreshToken", refreshToken);
            if (deviceLabel != null && !deviceLabel.trim().isEmpty()) {
                body.put("deviceLabel", deviceLabel.trim());
            }
            return parseAuth(postJson(normalizeBaseUrl(baseUrl) + "/api/v1/auth/refresh", null, body));
        } catch (JSONException e) {
            throw new IOException("Failed to build or parse refresh payload", e);
        }
    }

    public void logout(String baseUrl, String refreshToken) throws IOException, ApiException {
        try {
            JSONObject body = new JSONObject();
            body.put("refreshToken", refreshToken);
            postNoContent(normalizeBaseUrl(baseUrl) + "/api/v1/auth/logout", body);
        } catch (JSONException e) {
            throw new IOException("Failed to build logout payload", e);
        }
    }

    public List<PushResultItem> push(String baseUrl, String accessToken, JSONArray changes)
            throws IOException, ApiException {
        try {
            JSONObject body = new JSONObject();
            body.put("changes", changes);
            JSONObject json = postJson(normalizeBaseUrl(baseUrl) + "/api/v1/sync/push", accessToken, body);
            JSONArray array = json.getJSONArray("results");
            List<PushResultItem> items = new ArrayList<>(array.length());
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.getJSONObject(i);
                Instant updatedAt = item.isNull("serverUpdatedAt")
                        ? null
                        : Instant.parse(item.getString("serverUpdatedAt"));
                Long prevVer = item.isNull("previousServerVersion")
                        ? null
                        : item.getLong("previousServerVersion");
                PullRecord serverRecord = item.isNull("serverRecord")
                        ? null
                        : parsePullRecord(item.getJSONObject("serverRecord"));
                items.add(new PushResultItem(
                        item.getString("type"),
                        item.getString("id"),
                        item.getString("status"),
                        item.getLong("serverVersion"),
                        updatedAt,
                        prevVer,
                        serverRecord));
            }
            return items;
        } catch (JSONException e) {
            throw new IOException("Failed to parse push response", e);
        }
    }

    public PullResponse pull(String baseUrl, String accessToken, long cursor, int limit)
            throws IOException, ApiException {
        try {
            String url = normalizeBaseUrl(baseUrl) + "/api/v1/sync/pull?cursor=" + cursor + "&limit=" + limit;
            JSONObject json = getJson(url, accessToken);
            JSONArray array = json.getJSONArray("changes");
            List<PullRecord> records = new ArrayList<>(array.length());
            for (int i = 0; i < array.length(); i++) {
                records.add(parsePullRecord(array.getJSONObject(i)));
            }
            return new PullResponse(
                    records,
                    json.getLong("nextCursor"),
                    json.getBoolean("hasMore"),
                    json.getBoolean("resyncRequired"),
                    json.getBoolean("fullSnapshot"));
        } catch (JSONException e) {
            throw new IOException("Failed to parse pull response", e);
        }
    }

    public CatalogResponse fetchCatalog(String baseUrl, int sinceVersion)
            throws IOException, ApiException {
        try {
            String url = normalizeBaseUrl(baseUrl) + "/api/v1/catalog?sinceVersion=" + sinceVersion;
            JSONObject json = getJson(url, null);
            JSONObject catalog = json.isNull("catalog") ? null : json.optJSONObject("catalog");
            return new CatalogResponse(
                    json.getInt("version"),
                    json.getBoolean("upToDate"),
                    json.getString("checksum"),
                    catalog);
        } catch (JSONException e) {
            throw new IOException("Failed to parse catalog response", e);
        }
    }

    public static String normalizeBaseUrl(@Nullable String url) {
        String raw = url == null ? "" : url.trim();
        if (raw.isEmpty()) {
            return DEFAULT_BASE_URL;
        }
        while (raw.endsWith("/")) {
            raw = raw.substring(0, raw.length() - 1);
        }
        return raw;
    }

    private JSONObject getJson(String url, @Nullable String accessToken) throws IOException, ApiException {
        Map<String, String> headers = new LinkedHashMap<>();
        if (accessToken != null) {
            headers.put("Authorization", "Bearer " + accessToken);
        }
        HttpTransport.HttpResponse response = transport.execute(
                new HttpTransport.HttpRequest("GET", url, headers, null));
        return parseJsonOrThrow(response);
    }

    private JSONObject postJson(String url, @Nullable String accessToken, JSONObject body)
            throws IOException, ApiException {
        Map<String, String> headers = new LinkedHashMap<>();
        if (accessToken != null) {
            headers.put("Authorization", "Bearer " + accessToken);
        }
        HttpTransport.HttpResponse response = transport.execute(
                new HttpTransport.HttpRequest("POST", url, headers, body.toString()));
        return parseJsonOrThrow(response);
    }

    private void postNoContent(String url, JSONObject body) throws IOException, ApiException {
        HttpTransport.HttpResponse response = transport.execute(
                new HttpTransport.HttpRequest("POST", url, null, body.toString()));
        if (response.statusCode < 200 || response.statusCode >= 300) {
            throw toApiException(response);
        }
    }

    private static JSONObject parseJsonOrThrow(HttpTransport.HttpResponse response)
            throws IOException, ApiException {
        if (response.statusCode < 200 || response.statusCode >= 300) {
            throw toApiException(response);
        }
        try {
            return new JSONObject(response.body);
        } catch (JSONException e) {
            throw new IOException("Invalid JSON response from server", e);
        }
    }

    private static ApiException toApiException(HttpTransport.HttpResponse response) {
        String errorCode = null;
        String message = "HTTP " + response.statusCode;
        if (!response.body.isEmpty()) {
            try {
                JSONObject json = new JSONObject(response.body);
                if (!json.isNull("code")) {
                    errorCode = json.optString("code", null);
                }
                if (!json.isNull("detail")) {
                    message = json.optString("detail", message);
                } else if (!json.isNull("title")) {
                    message = json.optString("title", message);
                }
            } catch (JSONException ignored) {
                // Non-JSON error body; preserve status code message.
            }
        }
        return new ApiException(response.statusCode, errorCode, message);
    }

    private static AuthPayload parseAuth(JSONObject json) throws JSONException {
        JSONObject user = json.getJSONObject("user");
        String displayName = user.isNull("displayName") ? null : user.optString("displayName", null);
        long expiresIn = json.optLong("expiresInSeconds", 900L);
        long expiresAtMs = System.currentTimeMillis() + Math.max(30L, expiresIn - 30L) * 1000L;
        return new AuthPayload(
                json.getString("accessToken"),
                json.getString("refreshToken"),
                expiresAtMs,
                user.getString("id"),
                user.getString("email"),
                displayName);
    }

    private static PullRecord parsePullRecord(JSONObject json) throws JSONException {
        JSONObject payload = json.isNull("payload") ? null : json.optJSONObject("payload");
        return new PullRecord(
                json.getString("type"),
                json.getString("id"),
                json.getLong("serverVersion"),
                Instant.parse(json.getString("updatedAt")),
                json.getBoolean("deleted"),
                payload);
    }
}
