package io.github.thiagojosetj.gym;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OpenApiContractTest extends IntegrationTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void generatedOpenApiSpecMatchesVersionedContract() throws Exception {
        String actualYaml = mockMvc.perform(get("/v3/api-docs.yaml"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        String normalizedActual = normalize(actualYaml);
        Path contractPath = resolveContractPath();

        if (Boolean.getBoolean("flowgym.openapi.update")) {
            Files.writeString(contractPath, normalizedActual, StandardCharsets.UTF_8);
        }

        assertThat(contractPath)
                .withFailMessage("OpenAPI contract file not found at %s", contractPath.toAbsolutePath())
                .exists();

        String expectedYaml = normalize(Files.readString(contractPath, StandardCharsets.UTF_8));
        assertThat(normalizedActual)
                .withFailMessage("Generated OpenAPI spec differs from %s. Re-export api/openapi.yaml.", contractPath)
                .isEqualTo(expectedYaml);
    }

    private static Path resolveContractPath() {
        Path fromBackend = Path.of("../api/openapi.yaml");
        if (Files.exists(fromBackend) || Files.exists(Path.of("../api"))) {
            return fromBackend;
        }
        return Path.of("api/openapi.yaml");
    }

    private static String normalize(String yaml) {
        return yaml.replace("\r\n", "\n").stripTrailing() + "\n";
    }
}
