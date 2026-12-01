package io.github.thiagojosetj.gym.identity.domain;

import java.nio.charset.StandardCharsets;

/**
 * Enforces password boundaries before adaptive hashing.
 *
 * <p>Maximum of 72 UTF-8 bytes prevents silent truncation by BCrypt.
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_UTF8_BYTES = 72;

    private PasswordPolicy() {
    }

    public static void validate(String rawPassword) {
        if (rawPassword == null || rawPassword.length() < MIN_LENGTH) {
            throw IdentityErrorCode.WEAK_PASSWORD.exception();
        }
        if (rawPassword.indexOf('\0') >= 0) {
            throw IdentityErrorCode.WEAK_PASSWORD.exception(
                    "Password must not contain null characters.");
        }
        int utf8Bytes = rawPassword.getBytes(StandardCharsets.UTF_8).length;
        if (utf8Bytes > MAX_UTF8_BYTES) {
            throw IdentityErrorCode.WEAK_PASSWORD.exception();
        }
    }
}
