package io.github.thiagojosetj.gym.identity.domain;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Validated and normalized email address.
 *
 * <p>{@code normalized} is trimmed and lower-cased using {@link Locale#ROOT} for uniqueness checks.
 */
public record EmailAddress(String raw, String normalized) {

    public static final int MAX_LENGTH = 254;
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)+$");

    public static EmailAddress parse(String input) {
        if (input == null) {
            throw IdentityErrorCode.INVALID_EMAIL.exception();
        }
        String trimmed = input.trim();
        if (trimmed.isEmpty() || trimmed.length() > MAX_LENGTH) {
            throw IdentityErrorCode.INVALID_EMAIL.exception();
        }
        int at = trimmed.indexOf('@');
        if (at <= 0 || at > 64 || at != trimmed.lastIndexOf('@')) {
            throw IdentityErrorCode.INVALID_EMAIL.exception();
        }
        String local = trimmed.substring(0, at);
        if (local.startsWith(".") || local.endsWith(".") || local.contains("..")) {
            throw IdentityErrorCode.INVALID_EMAIL.exception();
        }
        if (!EMAIL_PATTERN.matcher(trimmed).matches()) {
            throw IdentityErrorCode.INVALID_EMAIL.exception();
        }
        String normalized = trimmed.toLowerCase(Locale.ROOT);
        return new EmailAddress(trimmed, normalized);
    }
}
