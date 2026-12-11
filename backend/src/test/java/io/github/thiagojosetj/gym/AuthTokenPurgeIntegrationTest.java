package io.github.thiagojosetj.gym;

import io.github.thiagojosetj.gym.identity.application.AuthTokenPurgeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration tests against real PostgreSQL 17 verifying {@link AuthTokenPurgeService} reclaims
 * expired/consumed identity tokens past the configured retention window while preserving active
 * tokens and revoked/expired refresh-token rows whose family still has an active sibling.
 */
class AuthTokenPurgeIntegrationTest extends IntegrationTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AuthTokenPurgeService authTokenPurgeService;

    @Test
    void preservesActiveAndRecentlyExpiredTokensWhilePurgingStaleOnes() throws Exception {
        JsonNode regA = register("purge-a@flowgym.example");
        String refreshA = regA.get("refreshToken").asString();
        mockMvc.perform(post("/api/v1/auth/password-reset/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", "purge-a@flowgym.example"))))
                .andExpect(status().isNoContent());

        JsonNode regB = register("purge-b@flowgym.example");
        UUID userB = UUID.fromString(regB.get("user").get("id").asString());
        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("token", emailDispatcher.verificationTokenFor(userB)))))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/password-reset/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", "purge-b@flowgym.example"))))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/v1/auth/password-reset/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "token", emailDispatcher.passwordResetTokenFor(userB),
                                "newPassword", "NewStrongPass!23"))))
                .andExpect(status().isNoContent());

        // Inside 7-day retention window: nothing may be purged yet (at T+0 or T+6d).
        assertThat(authTokenPurgeService.purgeExpiredTokens().total()).isZero();
        testClock.advance(Duration.ofDays(6));
        assertThat(authTokenPurgeService.purgeExpiredTokens().total()).isZero();

        // Advance past 7-day retention for T+0..T+24h expired/used/revoked tokens (T+8d + 1m).
        testClock.advance(Duration.ofDays(2).plusMinutes(1));
        AuthTokenPurgeService.PurgeResult result = authTokenPurgeService.purgeExpiredTokens();
        assertThat(result.refreshTokens()).isEqualTo(1);
        assertThat(result.emailVerificationTokens()).isEqualTo(2);
        assertThat(result.passwordResetTokens()).isEqualTo(2);

        // User A's active refresh token (30d TTL) survived and still rotates cleanly.
        assertThat(countRows("refresh_token")).isEqualTo(1);
        assertThat(countRows("email_verification_token")).isZero();
        assertThat(countRows("password_reset_token")).isZero();

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("refreshToken", refreshA))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty());

        // Once the rotated refresh token expires (30d) + retention (7d), all rows are reclaimed.
        testClock.advance(Duration.ofDays(38));
        AuthTokenPurgeService.PurgeResult finalPurge = authTokenPurgeService.purgeExpiredTokens();
        assertThat(finalPurge.refreshTokens()).isEqualTo(2);
        assertThat(countRows("refresh_token")).isZero();
    }

    @Test
    void keepsRevokedRefreshTokenWhenFamilyStillHasActiveSiblingToPreserveReuseDetection()
            throws Exception {
        JsonNode regC = register("purge-family@flowgym.example");
        UUID userC = UUID.fromString(regC.get("user").get("id").asString());
        String refresh1 = regC.get("refreshToken").asString();

        // Rotate refresh1 at T+0 -> refresh1 is revoked, refresh2 is active until T+30d.
        MvcResult rotated = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("refreshToken", refresh1))))
                .andExpect(status().isOk())
                .andReturn();
        String refresh2 = objectMapper.readTree(rotated.getResponse().getContentAsString())
                .get("refreshToken").asString();
        assertThat(refresh2).isNotEqualTo(refresh1);

        // Advance 8 days: refresh1.revoked_at is older than 7d retention, but refresh2 is still active.
        testClock.advance(Duration.ofDays(8));
        AuthTokenPurgeService.PurgeResult duringActiveFamily = authTokenPurgeService.purgeExpiredTokens();
        assertThat(duringActiveFamily.refreshTokens()).isZero();
        assertThat(countRows("refresh_token")).isEqualTo(2);

        // Replaying refresh1 must still trigger family-wide reuse revocation of refresh2.
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("refreshToken", refresh1))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("REFRESH_TOKEN_REUSED"));

        Integer activeForC = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM refresh_token WHERE user_id = ? AND revoked_at IS NULL",
                Integer.class,
                userC);
        assertThat(activeForC).isZero();

        // Advance 8 more days: entire family is revoked past retention with no active sibling.
        testClock.advance(Duration.ofDays(8));
        AuthTokenPurgeService.PurgeResult afterFamilyDead = authTokenPurgeService.purgeExpiredTokens();
        assertThat(afterFamilyDead.refreshTokens()).isEqualTo(2);
        assertThat(countRows("refresh_token")).isZero();
    }

    private int countRows(String table) {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
        return count == null ? 0 : count;
    }

    private JsonNode register(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "email", email,
                                "password", "StrongPass!23",
                                "displayName", "Athlete"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private String json(Object body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }
}
