package io.github.thiagojosetj.gym.identity.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TokenHasherTest {

    @Test
    void producesDeterministicSha256HexDigestDifferentFromRawToken() {
        String raw = "sample-opaque-token";
        String hash = TokenHasher.sha256Hex(raw);

        assertThat(hash)
                .hasSize(64)
                .matches("[0-9a-f]{64}")
                .isNotEqualTo(raw);
        assertThat(TokenHasher.sha256Hex(raw)).isEqualTo(hash);
    }

    @Test
    void rejectsBlankToken() {
        assertThatThrownBy(() -> TokenHasher.sha256Hex(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TokenHasher.sha256Hex("   ")).isInstanceOf(IllegalArgumentException.class);
    }
}
