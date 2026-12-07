package io.github.thiagojosetj.gym.domain.sharing;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ShareLinkParserTest {

    @Test
    public void normalizesShortCodeFromPlainDashedLowercaseAndUris() {
        assertEquals("ABCD2345", ShareLinkParser.normalizeCodeOrToken("abcd2345"));
        assertEquals("ABCD2345", ShareLinkParser.normalizeCodeOrToken(" abcd-2345 "));
        assertEquals("ABCD2345", ShareLinkParser.normalizeCodeOrToken("flowgym://share/abcd-2345"));
        assertEquals("ABCD2345", ShareLinkParser.normalizeCodeOrToken("flowgym://share/ABCD2345/"));
        assertEquals("ABCD2345", ShareLinkParser.normalizeCodeOrToken("https://flowgym.example/s/abcd2345?utm_source=qr"));
        assertEquals("ABCD2345", ShareLinkParser.normalizeCodeOrToken("https://api.example.com/shares/ABCD-2345"));
    }

    @Test
    public void preservesCaseOfOpaqueTokens() {
        String token = "AbCdEfGhIjKlMnOpQrStUvWxYz012345-_";
        assertEquals(token, ShareLinkParser.normalizeCodeOrToken(token));
        assertEquals(token, ShareLinkParser.normalizeCodeOrToken("https://flowgym.example/s/" + token));
        assertEquals(token, ShareLinkParser.normalizeCodeOrToken("flowgym://share/" + token));
    }

    @Test
    public void rejectsAmbiguousOrMalformedCodesAndLinks() {
        assertNull(ShareLinkParser.normalizeCodeOrToken(null));
        assertNull(ShareLinkParser.normalizeCodeOrToken("   "));
        // 0, 1, I, L, O are excluded from short code alphabet and shorter than opaque token length
        assertNull(ShareLinkParser.normalizeCodeOrToken("ABCD01IO"));
        assertNull(ShareLinkParser.normalizeCodeOrToken("ABCD123"));
        assertNull(ShareLinkParser.normalizeCodeOrToken("flowgym://other/ABCD2345"));
        assertNull(ShareLinkParser.normalizeCodeOrToken("https://flowgym.example/unknown/ABCD2345"));
        assertNull(ShareLinkParser.normalizeCodeOrToken("https://flowgym.example/s/ABCD2345/extra"));
    }

    @Test
    public void formatsShortCodeAndBuildsUrls() {
        assertEquals("ABCD-2345", ShareLinkParser.formatCodeForDisplay("abcd2345"));
        assertEquals("https://flowgym.example/s/ABCD2345",
                ShareLinkParser.buildShareUrl("https://flowgym.example/", "ABCD2345"));
        assertEquals("https://flowgym.example/s/ABCD2345",
                ShareLinkParser.buildShareUrl(null, "ABCD2345"));
        assertEquals("flowgym://share/ABCD2345", ShareLinkParser.buildDeepLink("ABCD2345"));
        assertTrue(ShareLinkParser.isValidShortCode("ABCD2345"));
        assertFalse(ShareLinkParser.isValidShortCode("ABCD01IL"));
    }
}
