package io.github.thiagojosetj.gym;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards operational hardening defaults in {@code backend/compose.yaml} and
 * {@code backend/Dockerfile} so regressions (re-exposing PostgreSQL port 5432, falling back to
 * weak secrets, shipping a root runtime user, or referencing an unowned domain) fail CI immediately.
 */
class OperationalConfigTest {

    private static Path backendFile(String name) {
        Path direct = Path.of(name);
        if (Files.exists(direct)) {
            return direct;
        }
        return Path.of("backend", name);
    }

    @Test
    void composeFileDoesNotExposePostgresPortAndRequiresCriticalSecrets() throws IOException {
        String compose = Files.readString(backendFile("compose.yaml"), StandardCharsets.UTF_8);

        assertFalse(compose.contains("5432:5432"), "PostgreSQL must not publish 5432 to host.");
        assertTrue(compose.contains("${POSTGRES_PASSWORD:?"), "POSTGRES_PASSWORD must fail fast if unset.");
        assertTrue(compose.contains("${AUTH_JWT_SECRET:?"), "AUTH_JWT_SECRET must fail fast if unset.");
        assertTrue(compose.contains("${SHARING_PUBLIC_BASE_URL:?"),
                "SHARING_PUBLIC_BASE_URL must fail fast if unset.");
        assertTrue(compose.contains("SWAGGER_UI_ENABLED: ${SWAGGER_UI_ENABLED:-false}"),
                "Swagger UI must stay disabled by default in container compose.");
        assertFalse(compose.contains("flowgym.app"),
                "Operational config must not hardcode unowned flowgym.app domain.");
    }

    @Test
    void dockerfileUsesNonRootRuntimeUserAndDefinesHealthcheck() throws IOException {
        String dockerfile = Files.readString(backendFile("Dockerfile"), StandardCharsets.UTF_8);

        assertTrue(dockerfile.contains("USER flowgym"), "Runtime image must drop root privileges.");
        assertTrue(dockerfile.contains("HEALTHCHECK"), "Runtime image must define a healthcheck.");
    }
}
