package io.github.thiagojosetj.gym.update;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.net.Network;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowNetwork;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.cert.Certificate;
import java.util.ArrayDeque;
import java.util.Queue;

import javax.net.ssl.HttpsURLConnection;

@RunWith(AndroidJUnit4.class)
@Config(application = Application.class)
public class UpdateClientTest {
    private static final String API = "https://api.github.com/repos/thiagojosetj/flowgym/releases/latest";
    private static final String URL_APK =
            "https://github.com/thiagojosetj/flowgym/releases/download/v0.10.7/FlowGym.apk";
    private static final String REDIRECT = "https://release-assets.githubusercontent.com/"
            + "github-production-release-asset/1383733685/12345678-1234-1234-1234-123456789abc?sig=secret";
    private static final String HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final UpdateRelease RELEASE = new UpdateRelease("0.10.7", 18, 3, HASH, URL_APK);
    private static final String ASSET = "{\"name\":\"FlowGym.apk\",\"state\":\"uploaded\",\"size\":3,"
            + "\"digest\":\"sha256:" + HASH + "\",\"browser_download_url\":\"" + URL_APK + "\"}";
    private static final String JSON = "{\"tag_name\":\"v0.10.7\",\"draft\":false,\"prerelease\":false,"
            + "\"body\":\"ignored\",\"assets\":[{\"name\":\"SHA256SUMS.txt\",\"digest\":null}," + ASSET + "]}";

    @Rule public TemporaryFolder cache = new TemporaryFolder();
    private final Queue<Response> responses = new ArrayDeque<>();
    private final UpdateClient.Connections transport = url -> {
        assertFalse("Unexpected request or redirect", responses.isEmpty());
        Response response = responses.remove();
        assertEquals(response.getURL().toExternalForm(), url.toExternalForm());
        return response;
    };
    private final UpdateClient client = new UpdateClient(transport);

    @Implements(Network.class)
    public static class JobNetwork {
        UpdateClient.Connections transport;

        @Implementation protected java.net.URLConnection openConnection(URL url) throws IOException {
            return transport.open(url);
        }
    }

    @Test @Config(shadows = JobNetwork.class)
    public void jobNetworkCarriesMetadataApkAndRedirectAndItsLossStopsTheDownload() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> UpdateClient.onNetwork(null));
        Network network = ShadowNetwork.newInstance(42);
        JobNetwork job = Shadow.extract(network);
        job.transport = transport;
        UpdateClient automatic = UpdateClient.onNetwork(network);
        enqueue(API, 200, JSON);
        enqueue(URL_APK, 302, "").location = REDIRECT;
        enqueue(REDIRECT, 200, "abc");
        File apk = automatic.download(cache.getRoot(), automatic.latest());
        assertTrue(responses.isEmpty());
        assertTrue(apk.delete());

        enqueue(URL_APK, 302, "").location = REDIRECT;
        job.transport = url -> {
            if (REDIRECT.equals(url.toExternalForm())) throw new IOException("Network lost");
            return transport.open(url);
        };
        assertThrows(IOException.class, () -> automatic.download(cache.getRoot(), RELEASE));
        assertTrue(responses.isEmpty());
        assertEquals(0, cache.getRoot().list().length);
    }

    private Response enqueue(String url, int status, String body) throws IOException {
        Response response = new Response(new URL(url), status, body);
        responses.add(response);
        return response;
    }

    @Test public void stableReleaseHasCanonicalUrlCodeAndDigestAndNoPersonalHeaders() throws Exception {
        Response response = enqueue(API, 200, JSON);
        assertEquals(RELEASE, client.latest());
        assertTrue(response.disconnected);
        assertFalse(response.getInstanceFollowRedirects());
        assertFalse(response.getUseCaches());
        assertEquals("FlowGym", response.getRequestProperty("User-Agent"));
        assertEquals("identity", response.getRequestProperty("Accept-Encoding"));
        assertNull(response.getRequestProperty("Authorization"));
        assertNull(response.getRequestProperty("Cookie"));
        assertTrue(response.getReadTimeout() > 0);
        assertTrue(response.getConnectTimeout() > 0);
    }

    @Test public void malformedAmbiguousAndUnpublishedAssetsCannotSupplyAnUpdate() throws Exception {
        for (String json : new String[]{
                JSON.replace("v0.10.7", "v0.10.07"),
                JSON.replace("v0.10.7", "v0.10.9999999999"),
                JSON.replace("v0.10.7", "v0.10.-1"),
                JSON.replace("\"draft\":false,", ""),
                JSON.replace("\"draft\":false", "\"draft\":true"),
                JSON.replace("\"prerelease\":false", "\"prerelease\":true"),
                JSON.replace("\"prerelease\":false", "\"prerelease\":\"false\""),
                JSON.replace("\"size\":3", "\"size\":\"3\""),
                JSON.replace("\"size\":3", "\"size\":3.1"),
                JSON.replace("\"size\":3", "\"size\":0"),
                JSON.replace("\"size\":3", "\"size\":52428801"),
                JSON.replace("\"size\":3", "\"size\":1,\"size\":3"),
                JSON.replace("uploaded", "new"),
                JSON.replace("FlowGym.apk", "Other.apk"),
                JSON.replace(HASH, HASH + "a"),
                JSON.replace("sha256:", "sha1:"),
                JSON.replace(URL_APK, URL_APK + "?x=1"),
                JSON.replace(URL_APK, URL_APK.replace("0.10.7", "0.10.8")),
                JSON.replace(ASSET, ASSET + "," + ASSET),
                JSON + "{}", JSON.substring(0, JSON.length() - 1)}) {
            Response response = enqueue(API, 200, json);
            assertThrows(json, IOException.class, client::latest);
            assertTrue(response.disconnected);
        }
    }

    @Test public void metadataNeverFollowsRedirectsAndBoundsUnknownLength() throws Exception {
        enqueue(API, 302, JSON).location = REDIRECT;
        assertThrows(IOException.class, client::latest);
        enqueue(API, 200, JSON + new String(new char[256 * 1024]).replace('\0', ' '));
        assertThrows(IOException.class, client::latest);
        enqueue(API, 200, "").body = new ByteArrayInputStream(new byte[]{(byte) 0xff});
        assertThrows(IOException.class, client::latest);
    }

    @Test public void verifiedFilesAreDistinctAndCarryOnlyTheDownloadedBytes() throws Exception {
        Response source = enqueue(URL_APK, 302, "");
        source.location = REDIRECT;
        Response asset = enqueue(REDIRECT, 200, "abc");
        asset.length = "3";
        File one = client.download(cache.getRoot(), RELEASE);
        assertTrue(source.disconnected && asset.disconnected);
        assertFalse(asset.getInstanceFollowRedirects());
        assertNull(asset.getRequestProperty("Referer"));
        assertEquals(cache.getRoot().getCanonicalFile(), one.getCanonicalFile().getParentFile());
        assertArrayEquals(new byte[]{97, 98, 99}, Files.readAllBytes(one.toPath()));
        enqueue(URL_APK, 200, "abc");
        File two = client.download(cache.getRoot(), RELEASE);
        assertNotEquals(one, two);
        assertTrue(one.isFile());
    }

    @Test public void redirectMustBeOneHttpsHopForThisRepositoryWithoutCredentialsOrPort() throws Exception {
        for (String location : new String[]{
                null, REDIRECT.replace("https:", "http:"), REDIRECT.replace("1383733685", "1"),
                REDIRECT.replace("com/", "com:443/"), REDIRECT.replace("com/", "com.example.org/"),
                REDIRECT.replace("https://", "https://user@"), REDIRECT.replace("asset/", "asset/../"),
                REDIRECT.replace("asset/", "asset%2F"), REDIRECT + "#fragment", REDIRECT.split("\\?")[0]}) {
            enqueue(URL_APK, 302, "").location = location;
            failsCleanly();
        }
        enqueue(URL_APK, 302, "").location = REDIRECT;
        enqueue(REDIRECT, 302, "").location = REDIRECT;
        failsCleanly();
        enqueue(URL_APK, 302, "").location = REDIRECT;
        enqueue(REDIRECT, 403, "secret");
        failsCleanly();
    }

    @Test public void changedRecipeCannotChangeTheFirstRequest() {
        for (UpdateRelease release : new UpdateRelease[]{
                new UpdateRelease("0.10.7", 17, 3, HASH, URL_APK),
                new UpdateRelease("0.10.7", 18, 3, HASH, "https://example.org/FlowGym.apk"),
                new UpdateRelease("0.10.7", 18, Long.MAX_VALUE, HASH, URL_APK),
                new UpdateRelease("0.10.7", 18, 3, null, URL_APK)}) {
            assertThrows(IOException.class, () -> client.download(cache.getRoot(), release));
        }
        assertEquals(0, cache.getRoot().list().length);
    }

    @Test public void partialOversizedEncodedAndChangedBodiesLeaveNoFile() throws Exception {
        enqueue(URL_APK, 200, "ab");
        failsCleanly();
        enqueue(URL_APK, 200, "abcd");
        failsCleanly();
        enqueue(URL_APK, 200, "abd");
        failsCleanly();
        enqueue(URL_APK, 200, "abc").length = "4";
        failsCleanly();
        enqueue(URL_APK, 200, "abc").encoding = "gzip";
        failsCleanly();
    }

    @Test public void interruptionAtTheLastChunkCancelsEvenACompleteMatchingFile() throws Exception {
        Response source = enqueue(URL_APK, 200, "abc");
        source.body = new ByteArrayInputStream(new byte[]{97, 98, 99}) {
            @Override public int read(byte[] buffer, int offset, int length) {
                Thread.currentThread().interrupt();
                return super.read(buffer, offset, length);
            }
        };
        try {
            assertThrows(InterruptedIOException.class, () -> client.download(cache.getRoot(), RELEASE));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
        assertTrue(source.disconnected);
        assertEquals(0, cache.getRoot().list().length);
    }

    private void failsCleanly() {
        IOException error = assertThrows(IOException.class, () -> client.download(cache.getRoot(), RELEASE));
        assertNull(error.getCause());
        assertFalse(error.getMessage().contains("secret"));
        assertEquals(0, cache.getRoot().list().length);
        assertTrue(responses.isEmpty());
    }

    /** Test transport: never open sockets, even for a malformed redirect. */
    private static final class Response extends HttpsURLConnection {
        InputStream body;
        String location;
        String encoding;
        String length;
        boolean disconnected;

        Response(URL url, int status, String content) {
            super(url);
            responseCode = status;
            body = new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
        }

        @Override public int getResponseCode() { return responseCode; }
        @Override public InputStream getInputStream() { return body; }
        @Override public String getHeaderField(String name) {
            switch (name) {
                case "Location": return location;
                case "Content-Length": return length;
                case "Content-Encoding": return encoding;
                default: return null;
            }
        }

        @Override public void disconnect() { disconnected = true; }
        @Override public void connect() { throw new AssertionError("Unexpected connection"); }
        @Override public boolean usingProxy() { return false; }
        @Override public String getCipherSuite() { throw new AssertionError(); }
        @Override public Certificate[] getLocalCertificates() { throw new AssertionError(); }
        @Override public Certificate[] getServerCertificates() { throw new AssertionError(); }
    }
}
