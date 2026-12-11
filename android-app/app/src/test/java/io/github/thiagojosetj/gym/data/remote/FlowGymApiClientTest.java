package io.github.thiagojosetj.gym.data.remote;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(RobolectricTestRunner.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class FlowGymApiClientTest {

    @FunctionalInterface
    private interface RouteHandler {
        HttpTransport.HttpResponse handle(String authHeader, String body);
    }

    private ServerSocket serverSocket;
    private ExecutorService executor;
    private String baseUrl;
    private final Map<String, RouteHandler> routes = new ConcurrentHashMap<>();

    @Before
    public void setUp() throws Exception {
        serverSocket = new ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"));
        baseUrl = "http://127.0.0.1:" + serverSocket.getLocalPort();
        executor = Executors.newCachedThreadPool();
        executor.submit(() -> {
            while (!serverSocket.isClosed()) {
                try {
                    Socket socket = serverSocket.accept();
                    executor.submit(() -> handleConnection(socket));
                } catch (IOException ignored) {
                    break;
                }
            }
        });
    }

    @After
    public void tearDown() throws Exception {
        serverSocket.close();
        executor.shutdownNow();
    }

    @Test
    public void releaseTransportRejectsCleartextHttpUrls() {
        UrlConnectionHttpTransport releaseTransport = new UrlConnectionHttpTransport(false);
        try {
            releaseTransport.execute(new HttpTransport.HttpRequest(
                    "GET", baseUrl + "/api/v1/catalog", null, null));
            fail("Expected IOException when cleartext HTTP is refused in release");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("Refusing insecure URL scheme"));
        }
    }

    @Test
    public void executesAuthPushPullAndCatalogOverLoopbackTcpSocket() throws Exception {
        AtomicReference<String> lastAuthHeader = new AtomicReference<>();
        routes.put("/api/v1/auth/login", (auth, body) -> new HttpTransport.HttpResponse(
                200,
                "{\"tokenType\":\"Bearer\",\"accessToken\":\"acc-1\","
                        + "\"refreshToken\":\"ref-1\",\"expiresInSeconds\":900,"
                        + "\"user\":{\"id\":\"u-1\",\"email\":\"a@b.c\",\"displayName\":\"Thiago\"}}"));
        routes.put("/api/v1/sync/push", (auth, body) -> {
            lastAuthHeader.set(auth);
            return new HttpTransport.HttpResponse(
                    200,
                    "{\"results\":[{\"type\":\"workout_template\",\"id\":\"t-1\","
                            + "\"status\":\"ACCEPTED\",\"serverVersion\":1,"
                            + "\"serverUpdatedAt\":\"2026-12-01T15:00:00Z\"}]}");
        });
        routes.put("/api/v1/sync/pull", (auth, body) -> new HttpTransport.HttpResponse(
                200,
                "{\"changes\":[],\"nextCursor\":7,\"hasMore\":false,"
                        + "\"resyncRequired\":false,\"fullSnapshot\":false}"));
        routes.put("/api/v1/catalog", (auth, body) -> new HttpTransport.HttpResponse(
                200,
                "{\"version\":3,\"upToDate\":true,\"checksum\":\"abc\",\"catalog\":null}"));

        FlowGymApiClient client = new FlowGymApiClient(new UrlConnectionHttpTransport(true));
        FlowGymApiClient.AuthPayload auth = client.login(baseUrl, "a@b.c", "StrongPass123", "Pixel");
        assertEquals("u-1", auth.userId);
        assertEquals("acc-1", auth.accessToken);
        assertEquals("ref-1", auth.refreshToken);

        JSONArray changes = new JSONArray().put(new JSONObject().put("id", "t-1"));
        List<FlowGymApiClient.PushResultItem> pushResults = client.push(baseUrl, auth.accessToken, changes);
        assertEquals("Bearer acc-1", lastAuthHeader.get());
        assertEquals(1, pushResults.size());
        assertEquals("ACCEPTED", pushResults.get(0).status);

        FlowGymApiClient.PullResponse pull = client.pull(baseUrl, auth.accessToken, 0L, 500);
        assertEquals(7L, pull.nextCursor);
        assertFalse(pull.resyncRequired);

        FlowGymApiClient.CatalogResponse catalog = client.fetchCatalog(baseUrl, 3);
        assertTrue(catalog.upToDate);
        assertNotNull(catalog.checksum);
    }

    @Test
    public void parsesProblemDetailErrorsIntoApiException() {
        routes.put("/api/v1/sync/pull", (auth, body) -> new HttpTransport.HttpResponse(
                401, "{\"status\":401,\"code\":\"UNAUTHORIZED\",\"detail\":\"Token expired\"}"));

        FlowGymApiClient client = new FlowGymApiClient(new UrlConnectionHttpTransport(true));
        try {
            client.pull(baseUrl, "expired-jwt", 0L, 500);
            fail("Expected ApiException");
        } catch (ApiException e) {
            assertTrue(e.isUnauthorized());
            assertFalse(e.isTransient());
            assertEquals("UNAUTHORIZED", e.errorCode);
            assertEquals("Token expired", e.getMessage());
        } catch (IOException e) {
            fail("Expected ApiException, got IOException: " + e.getMessage());
        }
    }

    @Test
    public void debugTransportRefusesCleartextHttpToNonLoopbackHost() {
        UrlConnectionHttpTransport debugTransport = new UrlConnectionHttpTransport(true);
        try {
            debugTransport.execute(new HttpTransport.HttpRequest(
                    "GET", "http://api.flowgym.example/api/v1/catalog", null, null));
            fail("Expected IOException for non-loopback cleartext HTTP");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("non-loopback"));
        }
    }

    @Test
    public void rejectsOversizedHttpResponsesByContentLengthAndByStreamedBytes() throws Exception {
        try {
            new UrlConnectionHttpTransport(true, 1023);
            fail("Expected IllegalArgumentException for maxResponseBytes < 1024");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("1024"));
        }

        String largeJson = "{\"pad\":\"" + "x".repeat(1200) + "\"}";
        routes.put("/api/v1/oversized", (auth, body) -> new HttpTransport.HttpResponse(200, largeJson));

        UrlConnectionHttpTransport bounded = new UrlConnectionHttpTransport(true, 1024);
        try {
            bounded.execute(new HttpTransport.HttpRequest(
                    "GET", baseUrl + "/api/v1/oversized", null, null));
            fail("Expected IOException for oversized HTTP response");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("exceeds max allowed size"));
        }

        assertEquals(1024, UrlConnectionHttpTransport.readUtf8Bounded(
                new ByteArrayInputStream(new byte[1024]), 1024).length());
        try {
            UrlConnectionHttpTransport.readUtf8Bounded(
                    new ByteArrayInputStream(new byte[1025]), 1024);
            fail("Expected IOException when streamed response exceeds maxBytes");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("exceeds max allowed size"));
        }
    }

    @Test
    public void doesNotFollowHttpRedirectsAndNeverLeaksAuthorizationHeader() throws Exception {
        AtomicBoolean targetHit = new AtomicBoolean(false);
        routes.put("/api/v1/redirect", (auth, body) ->
                new HttpTransport.HttpResponse(302, ""));
        routes.put("/api/v1/redirect-target", (auth, body) -> {
            targetHit.set(true);
            return new HttpTransport.HttpResponse(200, "{\"ok\":true}");
        });

        UrlConnectionHttpTransport transport = new UrlConnectionHttpTransport(true);
        HttpTransport.HttpResponse response = transport.execute(new HttpTransport.HttpRequest(
                "GET",
                baseUrl + "/api/v1/redirect",
                Collections.singletonMap("Authorization", "Bearer secret-jwt"),
                null));

        assertEquals(302, response.statusCode);
        assertFalse(targetHit.get());
    }

    @Test
    public void convertsMalformedServerResponsesAndUnknownEnumsIntoServerApiException() throws Exception {
        routes.put("/api/v1/catalog", (auth, body) ->
                new HttpTransport.HttpResponse(200, "not-valid-json"));
        routes.put("/api/v1/sync/pull", (auth, body) ->
                new HttpTransport.HttpResponse(
                        200,
                        "{\"changes\":[{\"type\":\"workout_template\",\"id\":\"t-1\","
                                + "\"serverVersion\":1,\"updatedAt\":\"not-an-instant\","
                                + "\"deleted\":false,\"payload\":null}],"
                                + "\"nextCursor\":1,\"hasMore\":false,"
                                + "\"resyncRequired\":false,\"fullSnapshot\":false}"));
        routes.put("/api/v1/shares/ABCD2345", (auth, body) ->
                new HttpTransport.HttpResponse(
                        200,
                        "{\"kind\":\"UNKNOWN_KIND\",\"code\":\"ABCD2345\",\"title\":\"X\","
                                + "\"includePlannedWeights\":false,\"includeNotes\":false,"
                                + "\"createdAt\":\"2026-09-21T12:00:00Z\",\"expiresAt\":null,"
                                + "\"template\":null,\"routine\":null}"));
        routes.put("/api/v1/shares/BADRANGE", (auth, body) ->
                new HttpTransport.HttpResponse(
                        200,
                        "{\"kind\":\"WORKOUT_TEMPLATE\",\"code\":\"BADRANGE\",\"title\":\"Bad\","
                                + "\"includePlannedWeights\":false,\"includeNotes\":false,"
                                + "\"createdAt\":\"2026-09-21T12:00:00Z\",\"expiresAt\":null,"
                                + "\"routine\":null,\"template\":{\"name\":\"Bad\",\"exercises\":[{"
                                + "\"position\":0,\"restSeconds\":60,\"sideMode\":\"COMBINED\","
                                + "\"exercise\":{\"name\":\"Supino\",\"trackingType\":\"WEIGHT_REPS\","
                                + "\"loadBasis\":\"TOTAL\",\"implementCount\":1,\"laterality\":\"BILATERAL\"},"
                                + "\"sets\":[{\"position\":0,\"targetRepsMin\":12,\"targetRepsMax\":8}]}]}}"));

        FlowGymApiClient client = new FlowGymApiClient(new UrlConnectionHttpTransport(true));

        assertServerResponseError(() -> client.fetchCatalog(baseUrl, 0));
        assertServerResponseError(() -> client.pull(baseUrl, "acc-1", 0L, 100));
        assertServerResponseError(() -> client.resolveShare(baseUrl, null, "ABCD2345"));
        assertServerResponseError(() -> client.resolveShare(baseUrl, null, "BADRANGE"));
    }

    @FunctionalInterface
    private interface ApiCall {
        void run() throws Exception;
    }

    private static void assertServerResponseError(ApiCall call) throws Exception {
        try {
            call.run();
            fail("Expected ApiException(502, INVALID_SERVER_RESPONSE)");
        } catch (ApiException expected) {
            assertEquals(502, expected.statusCode);
            assertEquals(ApiException.CODE_INVALID_SERVER_RESPONSE, expected.errorCode);
            assertTrue(expected.isTransient());
        }
    }

    private void handleConnection(Socket socket) {
        try (Socket s = socket;
             BufferedReader reader = new BufferedReader(
                     new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
             OutputStream out = s.getOutputStream()) {
            String requestLine = reader.readLine();
            if (requestLine == null) {
                return;
            }
            String[] parts = requestLine.split(" ");
            String pathWithQuery = parts.length > 1 ? parts[1] : "/";
            int qIdx = pathWithQuery.indexOf('?');
            String path = qIdx >= 0 ? pathWithQuery.substring(0, qIdx) : pathWithQuery;

            int contentLength = 0;
            String authHeader = null;
            String line;
            while ((line = reader.readLine()) != null && !line.isEmpty()) {
                int colon = line.indexOf(':');
                if (colon > 0) {
                    String name = line.substring(0, colon).trim();
                    String val = line.substring(colon + 1).trim();
                    if ("Content-Length".equalsIgnoreCase(name)) {
                        contentLength = Integer.parseInt(val);
                    } else if ("Authorization".equalsIgnoreCase(name)) {
                        authHeader = val;
                    }
                }
            }
            String body = "";
            if (contentLength > 0) {
                char[] buf = new char[contentLength];
                int read = 0;
                while (read < contentLength) {
                    int n = reader.read(buf, read, contentLength - read);
                    if (n < 0) {
                        break;
                    }
                    read += n;
                }
                body = new String(buf, 0, read);
            }

            RouteHandler handler = routes.get(path);
            HttpTransport.HttpResponse resp = handler == null
                    ? new HttpTransport.HttpResponse(404, "{}")
                    : handler.handle(authHeader, body);
            byte[] payload = resp.body.getBytes(StandardCharsets.UTF_8);
            String locationHeader = resp.statusCode == 302
                    ? "Location: " + baseUrl + "/api/v1/redirect-target\r\n"
                    : "";
            String header = "HTTP/1.1 " + resp.statusCode + " OK\r\n"
                    + locationHeader
                    + "Content-Type: application/json\r\n"
                    + "Content-Length: " + payload.length + "\r\n"
                    + "Connection: close\r\n\r\n";
            out.write(header.getBytes(StandardCharsets.UTF_8));
            out.write(payload);
            out.flush();
        } catch (IOException ignored) {
        }
    }
}
