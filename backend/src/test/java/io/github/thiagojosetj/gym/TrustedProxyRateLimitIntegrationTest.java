package io.github.thiagojosetj.gym;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Full Spring Security filter-chain integration tests verifying that
 * {@code flowgym.rate-limit.trusted-proxies} binds through {@code RateLimitProperties}
 * into {@code PublicEndpointRateLimitFilter}:
 * <ul>
 *     <li>Trusted proxies walk {@code X-Forwarded-For} right-to-left so forged leftmost hops
 *     cannot bypass rate limits while distinct real clients behind the same proxy stay isolated.</li>
 *     <li>Untrusted peers cannot spoof {@code X-Forwarded-For} at all.</li>
 * </ul>
 */
@TestPropertySource(properties = {
        "flowgym.rate-limit.trusted-proxies=10.0.0.0/24",
        "flowgym.rate-limit.auth-max-requests=20"
})
class TrustedProxyRateLimitIntegrationTest extends IntegrationTestSupport {

    @Autowired
    private MockMvc mockMvc;

    private static final String LOGIN_BODY = "{\"email\":\"nobody@example.com\",\"password\":\"WrongPass!12\"}";

    private static RequestPostProcessor fromRemote(String remoteAddr) {
        return request -> {
            request.setRemoteAddr(remoteAddr);
            return request;
        };
    }

    @Test
    void forgedLeftmostForwardedForCannotBypassRateLimitBehindTrustedProxy() throws Exception {
        // Real client 198.51.100.7 behind trusted proxy 10.0.0.5 spoofs a new leftmost IP every call.
        for (int i = 0; i < 20; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .with(fromRemote("10.0.0.5"))
                            .header("X-Forwarded-For", "192.0.2." + (i + 1) + ", 198.51.100.7")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(LOGIN_BODY))
                    .andExpect(status().isUnauthorized());
        }

        // 21st call from same real client 198.51.100.7 must still hit 429 despite a brand-new leftmost hop.
        mockMvc.perform(post("/api/v1/auth/login")
                        .with(fromRemote("10.0.0.5"))
                        .header("X-Forwarded-For", "203.0.113.250, 198.51.100.7")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LOGIN_BODY))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.code").value("RATE_LIMIT_EXCEEDED"));

        // Different real client 198.51.100.8 behind the same trusted proxy keeps its own bucket.
        mockMvc.perform(post("/api/v1/auth/login")
                        .with(fromRemote("10.0.0.5"))
                        .header("X-Forwarded-For", "198.51.100.8")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LOGIN_BODY))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void untrustedPeerCannotSpoofXForwardedForToEvadeRateLimit() throws Exception {
        for (int i = 0; i < 20; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .with(fromRemote("203.0.113.50"))
                            .header("X-Forwarded-For", "198.51.100." + (i + 1))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(LOGIN_BODY))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(post("/api/v1/auth/login")
                        .with(fromRemote("203.0.113.50"))
                        .header("X-Forwarded-For", "198.51.100.250")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LOGIN_BODY))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.code").value("RATE_LIMIT_EXCEEDED"));
    }
}
