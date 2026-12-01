package io.github.thiagojosetj.gym.identity.domain;

import io.github.thiagojosetj.gym.shared.domain.DomainException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PasswordPolicyTest {

    @Test
    void acceptsEightToSeventyTwoUtf8Bytes() {
        assertThatCode(() -> PasswordPolicy.validate("12345678")).doesNotThrowAnyException();
        assertThatCode(() -> PasswordPolicy.validate("a".repeat(72))).doesNotThrowAnyException();
    }

    @Test
    void rejectsTooShortOver72Utf8BytesAndNullByte() {
        assertThatThrownBy(() -> PasswordPolicy.validate(null)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> PasswordPolicy.validate("1234567")).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> PasswordPolicy.validate("a".repeat(73))).isInstanceOf(DomainException.class);
        // 37 x 2-byte UTF-8 chars = 74 bytes (> 72 bytes even though length is 37)
        assertThatThrownBy(() -> PasswordPolicy.validate("é".repeat(37))).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> PasswordPolicy.validate("valid\0pass")).isInstanceOf(DomainException.class);
    }
}
