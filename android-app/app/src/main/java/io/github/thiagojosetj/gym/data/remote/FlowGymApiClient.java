package io.github.thiagojosetj.gym.data.remote;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.thiagojosetj.gym.domain.sharing.ShareKind;
import io.github.thiagojosetj.gym.domain.sharing.SharedRoutineSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedTemplateSnapshot;

/**
 * REST API client for FlowGym accounts, synchronization, and authoritative catalog (ADR-0046).
 */
public final class FlowGymApiClient {

    public static final String DEFAULT_BASE_URL = "https://api.flowgym.local";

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

    public static final class ShareLinkRecord {
        public final String id;
        public final ShareKind kind;
        public final String sourceId;
        public final String title;
        public final String code;
        public final String token;
        public final String shareUrl;
        public final String deepLinkUrl;
        public final boolean includePlannedWeights;
        public final boolean includeNotes;
        public final Instant createdAt;
        @Nullable
        public final Instant expiresAt;
        @Nullable
        public final Instant revokedAt;

        public ShareLinkRecord(String id, ShareKind kind, String sourceId, String title,
                               String code, String token, String shareUrl, String deepLinkUrl,
                               boolean includePlannedWeights, boolean includeNotes,
                               Instant createdAt, @Nullable Instant expiresAt,
                               @Nullable Instant revokedAt) {
            this.id = id;
            this.kind = kind;
            this.sourceId = sourceId;
            this.title = title;
            this.code = code;
            this.token = token;
            this.shareUrl = shareUrl;
            this.deepLinkUrl = deepLinkUrl;
            this.includePlannedWeights = includePlannedWeights;
            this.includeNotes = includeNotes;
            this.createdAt = createdAt;
            this.expiresAt = expiresAt;
            this.revokedAt = revokedAt;
        }

        public boolean isActive(Instant now) {
            if (revokedAt != null) {
                return false;
            }
            return expiresAt == null || expiresAt.isAfter(now);
        }
    }

    public static final class ResolvedShareRecord {
        public final ShareKind kind;
        public final String code;
        public final String title;
        public final boolean includePlannedWeights;
        public final boolean includeNotes;
        public final Instant createdAt;
        @Nullable
        public final Instant expiresAt;
        @Nullable
        public final SharedTemplateSnapshot template;
        @Nullable
        public final SharedRoutineSnapshot routine;

        public ResolvedShareRecord(ShareKind kind, String code, String title,
                                   boolean includePlannedWeights, boolean includeNotes,
                                   Instant createdAt, @Nullable Instant expiresAt,
                                   @Nullable SharedTemplateSnapshot template,
                                   @Nullable SharedRoutineSnapshot routine) {
            this.kind = kind;
            this.code = code;
            this.title = title;
            this.includePlannedWeights = includePlannedWeights;
            this.includeNotes = includeNotes;
            this.createdAt = createdAt;
            this.expiresAt = expiresAt;
            this.template = template;
            this.routine = routine;
        }
    }

    private final HttpTransport transport;

    public FlowGymApiClient(HttpTransport transport) {
        this.transport = transport;
    }

    public AuthPayload register(String baseUrl, String email, String password,
                                @Nullable String displayName, @Nullable String deviceLabel)
            throws IOException, ApiException {
        JSONObject body = new JSONObject();
        try {
            body.put("email", email);
            body.put("password", password);
            if (displayName != null && !displayName.trim().isEmpty()) {
                body.put("displayName", displayName.trim());
            }
            if (deviceLabel != null && !deviceLabel.trim().isEmpty()) {
                body.put("deviceLabel", deviceLabel.trim());
            }
        } catch (JSONException e) {
            throw new IOException("Failed to build register payload", e);
        }
        JSONObject response = postJson(normalizeBaseUrl(baseUrl) + "/api/v1/auth/register", null, body);
        try {
            return parseAuth(response);
        } catch (JSONException | IllegalArgumentException e) {
            throw invalidServerResponse("Failed to parse register response", e);
        }
    }

    public AuthPayload login(String baseUrl, String email, String password, @Nullable String deviceLabel)
            throws IOException, ApiException {
        JSONObject body = new JSONObject();
        try {
            body.put("email", email);
            body.put("password", password);
            if (deviceLabel != null && !deviceLabel.trim().isEmpty()) {
                body.put("deviceLabel", deviceLabel.trim());
            }
        } catch (JSONException e) {
            throw new IOException("Failed to build login payload", e);
        }
        JSONObject response = postJson(normalizeBaseUrl(baseUrl) + "/api/v1/auth/login", null, body);
        try {
            return parseAuth(response);
        } catch (JSONException | IllegalArgumentException e) {
            throw invalidServerResponse("Failed to parse login response", e);
        }
    }

    public AuthPayload loginWithGoogle(String baseUrl, String idToken, @Nullable String deviceLabel)
            throws IOException, ApiException {
        JSONObject body = new JSONObject();
        try {
            body.put("idToken", idToken);
            if (deviceLabel != null && !deviceLabel.trim().isEmpty()) {
                body.put("deviceLabel", deviceLabel.trim());
            }
        } catch (JSONException e) {
            throw new IOException("Failed to build Google login payload", e);
        }
        JSONObject response = postJson(normalizeBaseUrl(baseUrl) + "/api/v1/auth/google", null, body);
        try {
            return parseAuth(response);
        } catch (JSONException | IllegalArgumentException e) {
            throw invalidServerResponse("Failed to parse Google login response", e);
        }
    }

    public AuthPayload refresh(String baseUrl, String refreshToken, @Nullable String deviceLabel)
            throws IOException, ApiException {
        JSONObject body = new JSONObject();
        try {
            body.put("refreshToken", refreshToken);
            if (deviceLabel != null && !deviceLabel.trim().isEmpty()) {
                body.put("deviceLabel", deviceLabel.trim());
            }
        } catch (JSONException e) {
            throw new IOException("Failed to build refresh payload", e);
        }
        JSONObject response = postJson(normalizeBaseUrl(baseUrl) + "/api/v1/auth/refresh", null, body);
        try {
            return parseAuth(response);
        } catch (JSONException | IllegalArgumentException e) {
            throw invalidServerResponse("Failed to parse refresh response", e);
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
        JSONObject body = new JSONObject();
        try {
            body.put("changes", changes);
        } catch (JSONException e) {
            throw new IOException("Failed to build push payload", e);
        }
        JSONObject json = postJson(normalizeBaseUrl(baseUrl) + "/api/v1/sync/push", accessToken, body);
        try {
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
        } catch (JSONException | DateTimeParseException | IllegalArgumentException e) {
            throw invalidServerResponse("Failed to parse push response", e);
        }
    }

    public PullResponse pull(String baseUrl, String accessToken, long cursor, int limit)
            throws IOException, ApiException {
        String url = normalizeBaseUrl(baseUrl) + "/api/v1/sync/pull?cursor=" + cursor + "&limit=" + limit;
        JSONObject json = getJson(url, accessToken);
        try {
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
        } catch (JSONException | DateTimeParseException | IllegalArgumentException e) {
            throw invalidServerResponse("Failed to parse pull response", e);
        }
    }

    public CatalogResponse fetchCatalog(String baseUrl, int sinceVersion)
            throws IOException, ApiException {
        String url = normalizeBaseUrl(baseUrl) + "/api/v1/catalog?sinceVersion=" + sinceVersion;
        JSONObject json = getJson(url, null);
        try {
            JSONObject catalog = json.isNull("catalog") ? null : json.optJSONObject("catalog");
            return new CatalogResponse(
                    json.getInt("version"),
                    json.getBoolean("upToDate"),
                    json.getString("checksum"),
                    catalog);
        } catch (JSONException | IllegalArgumentException e) {
            throw invalidServerResponse("Failed to parse catalog response", e);
        }
    }

    public ShareLinkRecord createShare(String baseUrl, String accessToken, JSONObject requestBody)
            throws IOException, ApiException {
        JSONObject json = postJson(normalizeBaseUrl(baseUrl) + "/api/v1/shares", accessToken, requestBody);
        try {
            return parseShareLinkRecord(json);
        } catch (JSONException | DateTimeParseException | IllegalArgumentException e) {
            throw invalidServerResponse("Failed to parse created share response", e);
        }
    }

    public List<ShareLinkRecord> listShares(String baseUrl, String accessToken,
                                            @Nullable ShareKind kind, @Nullable String sourceId)
            throws IOException, ApiException {
        StringBuilder url = new StringBuilder(normalizeBaseUrl(baseUrl)).append("/api/v1/shares");
        String sep = "?";
        if (kind != null) {
            url.append(sep).append("kind=").append(kind.name());
            sep = "&";
        }
        if (sourceId != null && !sourceId.trim().isEmpty()) {
            url.append(sep).append("sourceId=").append(urlEncode(sourceId.trim()));
        }
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer " + accessToken);
        HttpTransport.HttpResponse response = transport.execute(
                new HttpTransport.HttpRequest("GET", url.toString(), headers, null));
        if (response.statusCode < 200 || response.statusCode >= 300) {
            throw toApiException(response);
        }
        try {
            JSONArray array = new JSONArray(response.body);
            List<ShareLinkRecord> out = new ArrayList<>(array.length());
            for (int i = 0; i < array.length(); i++) {
                out.add(parseShareLinkRecord(array.getJSONObject(i)));
            }
            return out;
        } catch (JSONException | DateTimeParseException | IllegalArgumentException e) {
            throw invalidServerResponse("Failed to parse share list response", e);
        }
    }

    public ResolvedShareRecord resolveShare(String baseUrl, @Nullable String accessToken, String codeOrToken)
            throws IOException, ApiException {
        String encoded = urlEncode(codeOrToken).replace("+", "%20");
        String url = normalizeBaseUrl(baseUrl) + "/api/v1/shares/" + encoded;
        JSONObject json = getJson(url, accessToken);
        try {
            ShareKind kind = ShareKind.valueOf(json.getString("kind"));
            String expiresStr = ShareJsonCodec.optNullableString(json, "expiresAt");
            Instant expiresAt = expiresStr == null ? null : Instant.parse(expiresStr);
            SharedTemplateSnapshot template = json.isNull("template")
                    ? null : ShareJsonCodec.decodeTemplate(json.getJSONObject("template"));
            SharedRoutineSnapshot routine = json.isNull("routine")
                    ? null : ShareJsonCodec.decodeRoutine(json.getJSONObject("routine"));
            return new ResolvedShareRecord(
                    kind,
                    json.getString("code"),
                    json.getString("title"),
                    json.getBoolean("includePlannedWeights"),
                    json.getBoolean("includeNotes"),
                    Instant.parse(json.getString("createdAt")),
                    expiresAt,
                    template,
                    routine);
        } catch (JSONException | DateTimeParseException | IllegalArgumentException e) {
            throw invalidServerResponse("Failed to parse resolved share response", e);
        }
    }

    public void revokeShare(String baseUrl, String accessToken, String shareId)
            throws IOException, ApiException {
        String encoded = urlEncode(shareId);
        String url = normalizeBaseUrl(baseUrl) + "/api/v1/shares/" + encoded;
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer " + accessToken);
        HttpTransport.HttpResponse response = transport.execute(
                new HttpTransport.HttpRequest("DELETE", url, headers, null));
        if (response.statusCode < 200 || response.statusCode >= 300) {
            throw toApiException(response);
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

    private static String urlEncode(String value) {
        try {
            return URLEncoder.encode(value, StandardCharsets.UTF_8.name());
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException("UTF-8 unsupported", e);
        }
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
            throws ApiException {
        if (response.statusCode < 200 || response.statusCode >= 300) {
            throw toApiException(response);
        }
        try {
            return new JSONObject(response.body);
        } catch (JSONException e) {
            throw invalidServerResponse("Invalid JSON response from server", e);
        }
    }

    private static ApiException invalidServerResponse(String message, Throwable cause) {
        return new ApiException(502, ApiException.CODE_INVALID_SERVER_RESPONSE, message, cause);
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

    private static ShareLinkRecord parseShareLinkRecord(JSONObject json) throws JSONException {
        String expiresStr = ShareJsonCodec.optNullableString(json, "expiresAt");
        String revokedStr = ShareJsonCodec.optNullableString(json, "revokedAt");
        return new ShareLinkRecord(
                json.getString("id"),
                ShareKind.valueOf(json.getString("kind")),
                json.getString("sourceId"),
                json.getString("title"),
                json.getString("code"),
                json.getString("token"),
                json.getString("shareUrl"),
                json.getString("deepLinkUrl"),
                json.getBoolean("includePlannedWeights"),
                json.getBoolean("includeNotes"),
                Instant.parse(json.getString("createdAt")),
                expiresStr == null ? null : Instant.parse(expiresStr),
                revokedStr == null ? null : Instant.parse(revokedStr));
    }
}
