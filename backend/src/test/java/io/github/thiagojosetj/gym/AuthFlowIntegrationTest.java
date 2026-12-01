package io.github.thiagojosetj.gym;

import io.github.thiagojosetj.gym.identity.domain.GoogleIdentity;
import io.github.thiagojosetj.gym.identity.domain.TokenHasher;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthFlowIntegrationTest extends IntegrationTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void registersUserHashesRefreshTokenInDatabaseAndReadsMe() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "email", "Athlete@FlowGym.app",
                                "password", "StrongPass123",
                                "displayName", "Thiago",
                                "deviceLabel", "Galaxy S24+"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value("Athlete@FlowGym.app"))
                .andExpect(jsonPath("$.user.emailVerified").value(false))
                .andExpect(jsonPath("$.user.providers[0]").value("PASSWORD"))
                .andReturn();

        JsonNode authJson = objectMapper.readTree(result.getResponse().getContentAsString());
        String accessToken = authJson.get("accessToken").asString();
        String rawRefreshToken = authJson.get("refreshToken").asString();
        UUID userId = UUID.fromString(authJson.get("user").get("id").asString());

        String storedHash = jdbcTemplate.queryForObject(
                "SELECT token_hash FROM refresh_token WHERE user_id = ?",
                String.class,
                userId);
        assertThat(storedHash)
                .isEqualTo(TokenHasher.sha256Hex(rawRefreshToken))
                .isNotEqualTo(rawRefreshToken);

        String storedPasswordHash = jdbcTemplate.queryForObject(
                "SELECT password_hash FROM user_credential WHERE user_id = ? AND provider = 'PASSWORD'",
                String.class,
                userId);
        assertThat(storedPasswordHash)
                .startsWith("{bcrypt}")
                .isNotEqualTo("StrongPass123");

        mockMvc.perform(get("/api/v1/me")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(userId.toString()))
                .andExpect(jsonPath("$.email").value("Athlete@FlowGym.app"));
    }

    @Test
    void rejectsDuplicateEmailEvenWithDifferentCaseAndLoginWrongPassword() throws Exception {
        register("athlete@flowgym.app", "StrongPass123");

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "email", "ATHLETE@FLOWGYM.APP",
                                "password", "AnotherPass123"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "email", "athlete@flowgym.app",
                                "password", "WrongPassword"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "email", "ATHLETE@flowgym.app",
                                "password", "StrongPass123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());
    }

    @Test
    void rotatesRefreshTokenAndRevokesEntireFamilyEvenWhenReuseThrows401() throws Exception {
        JsonNode initial = register("rotate@flowgym.app", "StrongPass123");
        UUID userId = UUID.fromString(initial.get("user").get("id").asString());
        String refresh1 = initial.get("refreshToken").asString();

        testClock.advance(Duration.ofSeconds(5));
        MvcResult rotatedResult = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("refreshToken", refresh1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn();

        String refresh2 = objectMapper.readTree(rotatedResult.getResponse().getContentAsString())
                .get("refreshToken").asString();
        assertThat(refresh2).isNotEqualTo(refresh1);

        // Reuse old refresh1 -> 401 AND revokes the entire family (including refresh2) in PostgreSQL
        testClock.advance(Duration.ofSeconds(5));
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("refreshToken", refresh1))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("REFRESH_TOKEN_REUSED"));

        Integer activeTokens = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM refresh_token WHERE user_id = ? AND revoked_at IS NULL",
                Integer.class,
                userId);
        assertThat(activeTokens).isZero();

        // refresh2 must now fail because the family was revoked
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("refreshToken", refresh2))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("REFRESH_TOKEN_REUSED"));
    }

    @Test
    void verifiesEmailRejectsReplayAndHandlesResend() throws Exception {
        JsonNode reg = register("verify@flowgym.app", "StrongPass123");
        UUID userId = UUID.fromString(reg.get("user").get("id").asString());
        String accessToken = reg.get("accessToken").asString();
        String firstToken = emailDispatcher.verificationTokenFor(userId);
        assertThat(firstToken).isNotBlank();

        // Resend invalidates the first token and issues a second one
        mockMvc.perform(post("/api/v1/auth/verify-email/resend")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isNoContent());
        String secondToken = emailDispatcher.verificationTokenFor(userId);
        assertThat(secondToken).isNotBlank().isNotEqualTo(firstToken);

        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("token", firstToken))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EMAIL_VERIFICATION_TOKEN_INVALID"));

        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("token", secondToken))))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/me")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailVerified").value(true));

        // Replay of already-used token fails
        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("token", secondToken))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EMAIL_VERIFICATION_TOKEN_INVALID"));
    }

    @Test
    void resetsPasswordRevokesAllActiveRefreshTokensAndAvoidsEmailEnumeration() throws Exception {
        JsonNode reg = register("reset@flowgym.app", "OldPassword123");
        UUID userId = UUID.fromString(reg.get("user").get("id").asString());
        String refreshFromRegister = reg.get("refreshToken").asString();

        // Request reset for unknown email returns 204 without creating tokens
        mockMvc.perform(post("/api/v1/auth/password-reset/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", "nobody@flowgym.app"))))
                .andExpect(status().isNoContent());
        assertThat(emailDispatcher.passwordResetCount()).isZero();

        // Request reset for existing account
        mockMvc.perform(post("/api/v1/auth/password-reset/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", "reset@flowgym.app"))))
                .andExpect(status().isNoContent());

        String resetToken = emailDispatcher.passwordResetTokenFor(userId);
        assertThat(resetToken).isNotBlank();

        // Confirm password reset
        mockMvc.perform(post("/api/v1/auth/password-reset/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "token", resetToken,
                                "newPassword", "NewPassword456"))))
                .andExpect(status().isNoContent());

        // Old password fails, new password succeeds, and old refresh token was revoked
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "email", "reset@flowgym.app",
                                "password", "OldPassword123"))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "email", "reset@flowgym.app",
                                "password", "NewPassword456"))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("refreshToken", refreshFromRegister))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void handlesGoogleSignInCreationAccountLinkingAndRejectsUnverifiedGoogleEmail() throws Exception {
        googleIdTokenVerifier.registerToken(
                "google-unverified",
                new GoogleIdentity("sub-unverified", "unverified@gmail.com", false, "NoVerify"));

        mockMvc.perform(post("/api/v1/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("idToken", "google-unverified"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GOOGLE_EMAIL_UNVERIFIED"));

        // Existing password user with unverified email gets linked & emailVerified=true
        register("linked@gmail.com", "StrongPass123");
        googleIdTokenVerifier.registerToken(
                "google-linked",
                new GoogleIdentity("sub-linked", "linked@gmail.com", true, "Linked User"));

        mockMvc.perform(post("/api/v1/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("idToken", "google-linked"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.emailVerified").value(true))
                .andExpect(jsonPath("$.user.providers.length()").value(2));

        // Brand-new Google user is created directly as verified
        googleIdTokenVerifier.registerToken(
                "google-new",
                new GoogleIdentity("sub-new", "fresh@gmail.com", true, "Fresh Athlete"));

        MvcResult googleNewResult = mockMvc.perform(post("/api/v1/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("idToken", "google-new"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.email").value("fresh@gmail.com"))
                .andExpect(jsonPath("$.user.emailVerified").value(true))
                .andExpect(jsonPath("$.user.providers[0]").value("GOOGLE"))
                .andReturn();

        // A Google-only account can add a password via the password reset flow
        UUID freshUserId = UUID.fromString(
                objectMapper.readTree(googleNewResult.getResponse().getContentAsString())
                        .get("user").get("id").asString());
        mockMvc.perform(post("/api/v1/auth/password-reset/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", "fresh@gmail.com"))))
                .andExpect(status().isNoContent());

        String freshResetToken = emailDispatcher.passwordResetTokenFor(freshUserId);
        mockMvc.perform(post("/api/v1/auth/password-reset/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "token", freshResetToken,
                                "newPassword", "AddedPassword123"))))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "email", "fresh@gmail.com",
                                "password", "AddedPassword123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.providers.length()").value(2));
    }

    @Test
    void protectsPrivateEndpointsAndSupportsLogoutAndLogoutAll() throws Exception {
        mockMvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/logout-all")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/verify-email/resend")).andExpect(status().isUnauthorized());

        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        JsonNode sessionA = register("sessions@flowgym.app", "StrongPass123");
        String accessA = sessionA.get("accessToken").asString();
        String refreshA = sessionA.get("refreshToken").asString();

        MvcResult loginB = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "email", "sessions@flowgym.app",
                                "password", "StrongPass123"))))
                .andExpect(status().isOk())
                .andReturn();
        String refreshB = objectMapper.readTree(loginB.getResponse().getContentAsString())
                .get("refreshToken").asString();

        // Logout revokes only family A
        mockMvc.perform(post("/api/v1/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("refreshToken", refreshA))))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("refreshToken", refreshA))))
                .andExpect(status().isUnauthorized());

        // Logout-all revokes remaining family B
        mockMvc.perform(post("/api/v1/auth/logout-all")
                        .header("Authorization", "Bearer " + accessA))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("refreshToken", refreshB))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsExpiredRefreshVerificationAndResetTokens() throws Exception {
        JsonNode reg = register("expiry@flowgym.app", "StrongPass123");
        UUID userId = UUID.fromString(reg.get("user").get("id").asString());
        String refreshToken = reg.get("refreshToken").asString();
        String verificationToken = emailDispatcher.verificationTokenFor(userId);

        mockMvc.perform(post("/api/v1/auth/password-reset/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", "expiry@flowgym.app"))))
                .andExpect(status().isNoContent());
        String resetToken = emailDispatcher.passwordResetTokenFor(userId);

        // Advance 31 days -> all three tokens are expired
        testClock.advance(Duration.ofDays(31));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("refreshToken", refreshToken))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("REFRESH_TOKEN_EXPIRED"));

        // Verify expired refresh token was also persisted as revoked via REQUIRES_NEW
        Integer activeTokens = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM refresh_token WHERE user_id = ? AND revoked_at IS NULL",
                Integer.class,
                userId);
        assertThat(activeTokens).isZero();

        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("token", verificationToken))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EMAIL_VERIFICATION_TOKEN_EXPIRED"));

        mockMvc.perform(post("/api/v1/auth/password-reset/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "token", resetToken,
                                "newPassword", "AnotherPass123"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PASSWORD_RESET_TOKEN_EXPIRED"));
    }

    @Test
    void blocksSoftDeletedUserAndReturnsProblemDetailOnValidationErrors() throws Exception {
        JsonNode reg = register("deleted@flowgym.app", "StrongPass123");
        UUID userId = UUID.fromString(reg.get("user").get("id").asString());
        String accessToken = reg.get("accessToken").asString();
        String refreshToken = reg.get("refreshToken").asString();

        jdbcTemplate.update(
                "UPDATE app_user SET deleted_at = NOW() WHERE id = ?",
                userId);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "email", "deleted@flowgym.app",
                                "password", "StrongPass123"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("refreshToken", refreshToken))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("REFRESH_TOKEN_INVALID"));

        mockMvc.perform(get("/api/v1/me")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.email").exists());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    private JsonNode register(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", password))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString());
    }

    private String json(Object body) {
        return objectMapper.writeValueAsString(body);
    }
}
