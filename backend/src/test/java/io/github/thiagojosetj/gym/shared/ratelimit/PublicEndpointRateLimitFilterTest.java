package io.github.thiagojosetj.gym.shared.ratelimit;

import jakarta.servlet.ServletException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PublicEndpointRateLimitFilterTest {

    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZoneOffset.UTC);

    @Test
    void trustedProxyHonorsRealClientIpIsolatingDifferentCallersBehindSameProxy() throws Exception {
        PublicEndpointRateLimitFilter filter = filterWithTrustedProxies(List.of("172.16.0.0/12"), 2);

        // Client A exhausts its 2-request quota via trusted proxy 172.18.0.2
        assertThat(performGetShare(filter, "172.18.0.2", "198.51.100.1")).isEqualTo(200);
        assertThat(performGetShare(filter, "172.18.0.2", "198.51.100.1")).isEqualTo(200);
        assertThat(performGetShare(filter, "172.18.0.2", "198.51.100.1")).isEqualTo(429);

        // Client B behind the exact same proxy keeps its own bucket
        assertThat(performGetShare(filter, "172.18.0.2", "198.51.100.2")).isEqualTo(200);
        assertThat(performGetShare(filter, "172.18.0.2", "198.51.100.2")).isEqualTo(200);
        assertThat(performGetShare(filter, "172.18.0.2", "198.51.100.2")).isEqualTo(429);
    }

    @Test
    void untrustedPeerIgnoresForwardedForHeader() throws Exception {
        PublicEndpointRateLimitFilter filter = filterWithTrustedProxies(List.of("10.0.0.0/8"), 2);

        // Caller connects from untrusted 203.0.113.9 and rotates X-Forwarded-For on every call
        assertThat(performGetShare(filter, "203.0.113.9", "198.51.100.10")).isEqualTo(200);
        assertThat(performGetShare(filter, "203.0.113.9", "198.51.100.11")).isEqualTo(200);
        assertThat(performGetShare(filter, "203.0.113.9", "198.51.100.12")).isEqualTo(429);
    }

    @Test
    void forgedLeftmostForwardedForCannotBypassLimitBehindTrustedProxy() throws Exception {
        PublicEndpointRateLimitFilter filter = filterWithTrustedProxies(List.of("172.16.0.0/12"), 2);

        // Real client 198.51.100.55 injects a fresh spoofed IP on the left while proxy 172.18.0.2 appends real client IP
        assertThat(performGetShare(filter, "172.18.0.2", "1.1.1.1, 198.51.100.55")).isEqualTo(200);
        assertThat(performGetShare(filter, "172.18.0.2", "2.2.2.2, 198.51.100.55")).isEqualTo(200);
        assertThat(performGetShare(filter, "172.18.0.2", "3.3.3.3, 198.51.100.55")).isEqualTo(429);
    }

    @Test
    void rateLimitedHtmlPageHonorsAcceptLanguageAndSetsVaryHeader() throws Exception {
        PublicEndpointRateLimitFilter filter = filterWithTrustedProxies(List.of(), 1);

        assertThat(performGetShare(filter, "198.51.100.77", null)).isEqualTo(200);

        MockHttpServletResponse ptResponse = performGetShareResponse(filter, "198.51.100.77", null);
        assertThat(ptResponse.getStatus()).isEqualTo(429);
        assertThat(ptResponse.getHeader(HttpHeaders.VARY)).isEqualTo(HttpHeaders.ACCEPT_LANGUAGE);
        assertThat(ptResponse.getHeader("Content-Security-Policy")).contains("default-src 'none'");
        assertThat(ptResponse.getContentAsString())
                .contains("<html lang=\"pt-BR\">")
                .contains("Muitas requisições");

        MockHttpServletResponse enResponse = performGetShareResponse(filter, "198.51.100.77", "en-US,en;q=0.9");
        assertThat(enResponse.getStatus()).isEqualTo(429);
        assertThat(enResponse.getHeader(HttpHeaders.VARY)).isEqualTo(HttpHeaders.ACCEPT_LANGUAGE);
        assertThat(enResponse.getHeader("Content-Security-Policy")).contains("default-src 'none'");
        assertThat(enResponse.getContentAsString())
                .contains("<html lang=\"en\">")
                .contains("Too many requests");
    }

    private static PublicEndpointRateLimitFilter filterWithTrustedProxies(
            List<String> trustedProxies, int maxShareRequests) {
        RateLimitProperties props = new RateLimitProperties(
                true,
                trustedProxies,
                20,
                Duration.ofSeconds(60),
                maxShareRequests,
                Duration.ofSeconds(60));
        PublicRateLimiter limiter = new PublicRateLimiter(props, FIXED_CLOCK);
        return new PublicEndpointRateLimitFilter(limiter, props, new ObjectMapper());
    }

    private static int performGetShare(
            PublicEndpointRateLimitFilter filter, String remoteAddr, String xForwardedFor)
            throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/s/ABCD2345");
        request.setRemoteAddr(remoteAddr);
        if (xForwardedFor != null) {
            request.addHeader("X-Forwarded-For", xForwardedFor);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        return response.getStatus();
    }

    private static MockHttpServletResponse performGetShareResponse(
            PublicEndpointRateLimitFilter filter, String remoteAddr, String acceptLanguage)
            throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/s/ABCD2345");
        request.setRemoteAddr(remoteAddr);
        if (acceptLanguage != null) {
            request.addHeader(HttpHeaders.ACCEPT_LANGUAGE, acceptLanguage);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        return response;
    }
}
