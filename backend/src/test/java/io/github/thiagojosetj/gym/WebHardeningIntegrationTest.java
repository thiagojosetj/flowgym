package io.github.thiagojosetj.gym;

import io.github.thiagojosetj.gym.identity.application.AuthProperties;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration tests verifying clean client 4xx ProblemDetail mappings (never 500 on malformed web
 * inputs), global {@code Referrer-Policy} security headers, and sharing set rep-range validation.
 */
class WebHardeningIntegrationTest extends IntegrationTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private AuthProperties authProperties;

    @Test
    void mapsMalformedClientRequestsToExact4xxProblemDetailsInsteadOf500() throws Exception {
        String token = registerAndGetToken("web-hardening@flowgym.example");

        mockMvc.perform(get("/api/v1/catalog")
                        .queryParam("sinceVersion", "notanumber"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));

        mockMvc.perform(get("/api/v1/shares")
                        .header("Authorization", "Bearer " + token)
                        .queryParam("kind", "INVALID"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));

        mockMvc.perform(delete("/api/v1/shares/not-a-uuid")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));

        mockMvc.perform(get("/api/v1/sync/pull")
                        .header("Authorization", "Bearer " + token)
                        .queryParam("cursor", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));

        mockMvc.perform(put("/api/v1/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("plain text body"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));

        mockMvc.perform(get("/api/v1/does-not-exist")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void setsSecurityHeadersOnApiResponses() throws Exception {
        String token = registerAndGetToken("headers@flowgym.example");

        mockMvc.perform(get("/api/v1/catalog"))
                .andExpect(status().isOk())
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cache-Control", Matchers.containsString("no-store")));

        mockMvc.perform(get("/api/v1/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    void rejectsInvertedRepRangeWhenPublishingShare() throws Exception {
        String token = registerAndGetToken("rep-range@flowgym.example");

        String invertedBody = objectMapper.writeValueAsString(Map.of(
                "kind", "WORKOUT_TEMPLATE",
                "template", templateWithRepRange(12, 8)));

        mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invertedBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SHARE_PAYLOAD"));

        String equalBody = objectMapper.writeValueAsString(Map.of(
                "kind", "WORKOUT_TEMPLATE",
                "template", templateWithRepRange(8, 8)));

        mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(equalBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").isNotEmpty());
    }

    @Test
    void rejectsAccessTokensMissingExpOrWithNonUuidSubjectWith401() throws Exception {
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();

        String missingExpToken = jwtEncoder.encode(JwtEncoderParameters.from(
                header,
                JwtClaimsSet.builder()
                        .issuer(authProperties.jwtIssuer())
                        .subject(UUID.randomUUID().toString())
                        .issuedAt(testClock.instant())
                        .build()))
                .getTokenValue();

        mockMvc.perform(get("/api/v1/me")
                        .header("Authorization", "Bearer " + missingExpToken))
                .andExpect(status().isUnauthorized());

        String nonUuidSubjectToken = jwtEncoder.encode(JwtEncoderParameters.from(
                header,
                JwtClaimsSet.builder()
                        .issuer(authProperties.jwtIssuer())
                        .subject("not-a-uuid")
                        .issuedAt(testClock.instant())
                        .expiresAt(testClock.instant().plusSeconds(300))
                        .build()))
                .getTokenValue();

        mockMvc.perform(get("/api/v1/me")
                        .header("Authorization", "Bearer " + nonUuidSubjectToken))
                .andExpect(status().isUnauthorized());
    }

    private String registerAndGetToken(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "StrongPass!23",
                                "displayName", "Athlete"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken")
                .asString();
    }

    private static Map<String, Object> templateWithRepRange(int minReps, int maxReps) {
        Map<String, Object> setMap = new LinkedHashMap<>();
        setMap.put("position", 0);
        setMap.put("targetRepsMin", minReps);
        setMap.put("targetRepsMax", maxReps);
        setMap.put("restSeconds", 90);

        Map<String, Object> exercise = new LinkedHashMap<>();
        exercise.put("catalogCode", "barbell_bench_press");
        exercise.put("name", "Supino reto com barra");
        exercise.put("trackingType", "WEIGHT_REPS");
        exercise.put("loadBasis", "TOTAL");
        exercise.put("implementCount", 1);
        exercise.put("laterality", "BILATERAL");
        exercise.put("primaryMuscleCodes", List.of("chest.middle"));
        exercise.put("secondaryMuscleCodes", List.of("triceps"));
        exercise.put("equipmentCodes", List.of("barbell"));

        Map<String, Object> tplExercise = new LinkedHashMap<>();
        tplExercise.put("position", 0);
        tplExercise.put("restSeconds", 90);
        tplExercise.put("sideMode", "COMBINED");
        tplExercise.put("exercise", exercise);
        tplExercise.put("sets", List.of(setMap));

        Map<String, Object> tpl = new LinkedHashMap<>();
        tpl.put("sourceTemplateId", UUID.randomUUID().toString());
        tpl.put("name", "Treino Faixa");
        tpl.put("groups", List.of());
        tpl.put("exercises", List.of(tplExercise));
        return tpl;
    }
}
