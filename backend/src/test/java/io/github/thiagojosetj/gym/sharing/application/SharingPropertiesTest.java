package io.github.thiagojosetj.gym.sharing.application;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SharingPropertiesTest {

    @Test
    void rejectsBlankPublicBaseUrlAndTrimsTrailingSlashes() {
        SharingProperties trimmed = new SharingProperties(
                "  https://flowgym.example///  ", 365, 262_144, 100);
        assertThat(trimmed.publicBaseUrl()).isEqualTo("https://flowgym.example");

        assertThatThrownBy(() -> new SharingProperties("   ", 365, 262_144, 100))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SharingProperties(null, 365, 262_144, 100))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsOutOfBoundsSnapshotByteCapAndActiveShareQuota() {
        assertThatThrownBy(() -> new SharingProperties("https://flowgym.example", 365, 1023, 100))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SharingProperties("https://flowgym.example", 365, 262_144, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void applicationYamlDoesNotDefineUnownedFallbackForSharingPublicBaseUrl() throws Exception {
        String yaml = new String(
                new ClassPathResource("application.yml").getInputStream().readAllBytes(),
                StandardCharsets.UTF_8);
        assertThat(yaml).contains("public-base-url: ${SHARING_PUBLIC_BASE_URL}");
        assertThat(yaml).contains("SHARING_MAX_SNAPSHOT_BYTES");
        assertThat(yaml).contains("SHARING_MAX_ACTIVE_SHARES_PER_USER");
        assertThat(yaml).doesNotContain("flowgym.app");
    }
}
