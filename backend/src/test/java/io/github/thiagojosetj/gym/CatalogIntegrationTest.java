package io.github.thiagojosetj.gym;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CatalogIntegrationTest extends IntegrationTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void returnsBundledV3CatalogWhenClientIsBehindAndMarksUpToDateWhenAtV3() throws Exception {
        mockMvc.perform(get("/api/v1/catalog").param("sinceVersion", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(3))
                .andExpect(jsonPath("$.upToDate").value(false))
                .andExpect(jsonPath("$.checksum").isNotEmpty())
                .andExpect(jsonPath("$.catalog.version").value(3))
                .andExpect(jsonPath("$.catalog.exercises.length()").value(81));

        mockMvc.perform(get("/api/v1/catalog").param("sinceVersion", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(3))
                .andExpect(jsonPath("$.upToDate").value(true))
                .andExpect(jsonPath("$.catalog").doesNotExist());
    }

    @Test
    void rejectsNegativeCatalogVersion() throws Exception {
        mockMvc.perform(get("/api/v1/catalog").param("sinceVersion", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CATALOG_VERSION"));
    }
}
