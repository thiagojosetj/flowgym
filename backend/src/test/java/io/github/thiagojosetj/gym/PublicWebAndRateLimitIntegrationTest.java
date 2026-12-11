package io.github.thiagojosetj.gym;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PublicWebAndRateLimitIntegrationTest extends IntegrationTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void servesEscapedHtmlLandingPageForTemplateAndRoutineAndHandlesGoneAndNotFound() throws Exception {
        String authorToken = registerAndGetToken("landing-author@flowgym.app");

        // Publish template with XSS payload in title
        String xssTitle = "<script>alert('xss')</script> Push A";
        MvcResult tplRes = mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + authorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "kind", "WORKOUT_TEMPLATE",
                                "template", sampleTemplate(UUID.randomUUID().toString(), xssTitle)))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode tplSummary = objectMapper.readTree(tplRes.getResponse().getContentAsString());
        String tplId = tplSummary.get("id").asString();
        String tplCode = tplSummary.get("code").asString();
        String tplOpaqueToken = tplSummary.get("token").asString();
        String formattedTplCode = tplCode.substring(0, 4) + "-" + tplCode.substring(4);

        mockMvc.perform(get("/s/" + tplCode))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("text/html")))
                .andExpect(header().string(HttpHeaders.VARY, containsString(HttpHeaders.ACCEPT_LANGUAGE)))
                .andExpect(header().string("Content-Security-Policy", containsString("default-src 'none'")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(content().string(containsString("<html lang=\"pt-BR\">")))
                .andExpect(content().string(containsString("Treino compartilhado")))
                .andExpect(content().string(containsString("&lt;script&gt;alert(&#39;xss&#39;)&lt;/script&gt; Push A")))
                .andExpect(content().string(not(containsString("<script>alert"))))
                .andExpect(content().string(containsString("flowgym://share/" + tplCode)))
                .andExpect(content().string(containsString(formattedTplCode)))
                .andExpect(content().string(not(containsString(tplOpaqueToken))));

        // Publish routine with 1 day expiration
        MvcResult routineRes = mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + authorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "kind", "ROUTINE",
                                "expiresInDays", 1,
                                "routine", sampleRoutine("Upper / Lower")))))
                .andExpect(status().isCreated())
                .andReturn();
        String routineCode = objectMapper.readTree(routineRes.getResponse().getContentAsString())
                .get("code").asString();

        mockMvc.perform(get("/s/" + routineCode))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Rotina compartilhada")))
                .andExpect(content().string(containsString("Upper / Lower")))
                .andExpect(content().string(containsString("flowgym://share/" + routineCode)));

        // Not found -> 404 HTML
        mockMvc.perform(get("/s/NOTFOUND"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("Content-Type", containsString("text/html")))
                .andExpect(header().string("Content-Security-Policy", containsString("default-src 'none'")));

        // Revoked -> 410 HTML
        mockMvc.perform(delete("/api/v1/shares/" + tplId)
                        .header("Authorization", "Bearer " + authorToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/s/" + tplCode))
                .andExpect(status().isGone())
                .andExpect(header().string("Content-Type", containsString("text/html")))
                .andExpect(content().string(containsString("revogado")));

        // Expired -> 410 HTML
        testClock.advance(Duration.ofHours(25));
        mockMvc.perform(get("/s/" + routineCode))
                .andExpect(status().isGone())
                .andExpect(header().string("Content-Type", containsString("text/html")))
                .andExpect(content().string(containsString("expirado")));
    }

    @Test
    void servesEnglishHtmlLandingAndErrorPagesWhenAcceptLanguagePrefersEnglish() throws Exception {
        String authorToken = registerAndGetToken("landing-en-author@flowgym.app");

        String xssTitle = "<script>alert('xss')</script> Upper En";
        MvcResult tplRes = mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + authorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "kind", "WORKOUT_TEMPLATE",
                                "template", sampleTemplate(UUID.randomUUID().toString(), xssTitle)))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode tplSummary = objectMapper.readTree(tplRes.getResponse().getContentAsString());
        String tplId = tplSummary.get("id").asString();
        String tplCode = tplSummary.get("code").asString();

        mockMvc.perform(get("/s/" + tplCode)
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "en-US,en;q=0.9"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.VARY, containsString(HttpHeaders.ACCEPT_LANGUAGE)))
                .andExpect(header().string("Content-Security-Policy", containsString("default-src 'none'")))
                .andExpect(content().string(containsString("<html lang=\"en\">")))
                .andExpect(content().string(containsString("Shared workout")))
                .andExpect(content().string(containsString("Manual import code")))
                .andExpect(content().string(containsString("Open in FlowGym")))
                .andExpect(content().string(containsString("1 exercise &middot; 1 planned set.")))
                .andExpect(content().string(containsString("Planned loads: not included &middot; Notes: not included.")))
                .andExpect(content().string(containsString("&lt;script&gt;alert(&#39;xss&#39;)&lt;/script&gt; Upper En")))
                .andExpect(content().string(not(containsString("<script>alert"))));

        // Weighted fallback to English and explicit Portuguese priority / malformed header fallback
        MvcResult routineRes = mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + authorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "kind", "ROUTINE",
                                "expiresInDays", 1,
                                "routine", sampleRoutine("PPL Cycle")))))
                .andExpect(status().isCreated())
                .andReturn();
        String routineCode = objectMapper.readTree(routineRes.getResponse().getContentAsString())
                .get("code").asString();

        mockMvc.perform(get("/s/" + routineCode)
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "fr-FR, en;q=0.8, pt-BR;q=0.4"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<html lang=\"en\">")))
                .andExpect(content().string(containsString("Shared routine")))
                .andExpect(content().string(containsString("Cycle &middot; 1 workout across 2 days.")));

        mockMvc.perform(get("/s/" + tplCode)
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "pt-BR,pt;q=0.9,en;q=0.5"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<html lang=\"pt-BR\">")))
                .andExpect(content().string(containsString("Treino compartilhado")));

        mockMvc.perform(get("/s/" + tplCode)
                        .header(HttpHeaders.ACCEPT_LANGUAGE, ";;;invalid"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<html lang=\"pt-BR\">")))
                .andExpect(content().string(containsString("Treino compartilhado")));

        // 404, 410 revoked, and 410 expired error pages in English
        mockMvc.perform(get("/s/NOTFOUND")
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(status().isNotFound())
                .andExpect(header().string(HttpHeaders.VARY, containsString(HttpHeaders.ACCEPT_LANGUAGE)))
                .andExpect(content().string(containsString("<html lang=\"en\">")))
                .andExpect(content().string(containsString("Link not found")));

        mockMvc.perform(delete("/api/v1/shares/" + tplId)
                        .header("Authorization", "Bearer " + authorToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/s/" + tplCode)
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "en-GB"))
                .andExpect(status().isGone())
                .andExpect(header().string(HttpHeaders.VARY, containsString(HttpHeaders.ACCEPT_LANGUAGE)))
                .andExpect(content().string(containsString("<html lang=\"en\">")))
                .andExpect(content().string(containsString("Link revoked")));

        testClock.advance(Duration.ofHours(25));
        mockMvc.perform(get("/s/" + routineCode)
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "en-US"))
                .andExpect(status().isGone())
                .andExpect(header().string(HttpHeaders.VARY, containsString(HttpHeaders.ACCEPT_LANGUAGE)))
                .andExpect(content().string(containsString("<html lang=\"en\">")))
                .andExpect(content().string(containsString("Link expired")));
    }

    @Test
    void servesDefaultEmptyAssetLinksDocument() throws Exception {
        mockMvc.perform(get("/.well-known/assetlinks.json"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("[]"));
    }

    @Test
    void rateLimitsAuthEndpointsAndIgnoresUntrustedForwardedForHeader() throws Exception {
        String loginBody = objectMapper.writeValueAsString(Map.of(
                "email", "missing@flowgym.app",
                "password", "WrongPass!23"));

        for (int i = 0; i < 20; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginBody))
                    .andExpect(status().isUnauthorized());
        }

        // 21st request must be blocked even if caller spoofs X-Forwarded-For (trustedProxies empty by default)
        mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-Forwarded-For", "203.0.113.99")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.code").value("RATE_LIMIT_EXCEEDED"));

        // Advancing clock past 60s window restores access
        testClock.advance(Duration.ofSeconds(61));
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rateLimitsPublicShareResolutionWithoutBlockingAuthenticatedListing() throws Exception {
        String authorToken = registerAndGetToken("share-rl@flowgym.app");
        MvcResult created = mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + authorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "kind", "WORKOUT_TEMPLATE",
                                "template", sampleTemplate(UUID.randomUUID().toString(), "Pull A")))))
                .andExpect(status().isCreated())
                .andReturn();
        String code = objectMapper.readTree(created.getResponse().getContentAsString())
                .get("code").asString();

        // Exhaust 60 public resolution calls across API + /s landing page
        for (int i = 0; i < 30; i++) {
            mockMvc.perform(get("/api/v1/shares/" + code)).andExpect(status().isOk());
            mockMvc.perform(get("/s/" + code)).andExpect(status().isOk());
        }

        mockMvc.perform(get("/api/v1/shares/" + code))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.code").value("RATE_LIMIT_EXCEEDED"));

        mockMvc.perform(get("/s/" + code))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(header().string("Content-Type", containsString("text/html")));

        // Authenticated list endpoint GET /api/v1/shares is not subject to public share rate limit
        mockMvc.perform(get("/api/v1/shares")
                        .header("Authorization", "Bearer " + authorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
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

    private static Map<String, Object> sampleTemplate(String sourceTemplateId, String name) {
        Map<String, Object> setMap = new LinkedHashMap<>();
        setMap.put("position", 0);
        setMap.put("targetRepsMin", 8);
        setMap.put("targetRepsMax", 10);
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
        tpl.put("sourceTemplateId", sourceTemplateId);
        tpl.put("name", name);
        tpl.put("groups", List.of());
        tpl.put("exercises", List.of(tplExercise));
        return tpl;
    }

    private static Map<String, Object> sampleRoutine(String name) {
        Map<String, Object> slot0 = new LinkedHashMap<>();
        slot0.put("dayIndex", 0);
        slot0.put("templateIndex", 0);
        slot0.put("label", "Upper");

        Map<String, Object> slot1 = new LinkedHashMap<>();
        slot1.put("dayIndex", 1);
        slot1.put("templateIndex", null);
        slot1.put("label", "Descanso");

        Map<String, Object> routine = new LinkedHashMap<>();
        routine.put("sourceRoutineId", UUID.randomUUID().toString());
        routine.put("name", name);
        routine.put("kind", "CYCLE");
        routine.put("slots", List.of(slot0, slot1));
        routine.put("templates", List.of(sampleTemplate(UUID.randomUUID().toString(), "Upper")));
        return routine;
    }
}
