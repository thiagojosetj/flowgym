package io.github.thiagojosetj.gym.sharing.domain;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;

/**
 * Generates unambiguous 8-character share codes (no 0, 1, I, L, O) and 256-bit URL-safe tokens.
 */
public final class ShareCodeGenerator {

    public static final String CODE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    public static final int CODE_LENGTH = 8;
    private static final int TOKEN_BYTES = 32;

    private final SecureRandom random = new SecureRandom();

    public String nextShortCode() {
        StringBuilder sb = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            sb.append(CODE_ALPHABET.charAt(random.nextInt(CODE_ALPHABET.length())));
        }
        return sb.toString();
    }

    public String nextOpaqueToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * Normalizes a user-supplied share code (strips spaces/dashes and uppercases) when it matches
     * the unambiguous short-code alphabet; returns {@code null} otherwise.
     */
    public static String normalizeShortCodeIfValid(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        StringBuilder compact = new StringBuilder(trimmed.length());
        for (int i = 0; i < trimmed.length(); i++) {
            char ch = trimmed.charAt(i);
            if (ch != '-' && ch != ' ') {
                compact.append(ch);
            }
        }
        if (compact.length() != CODE_LENGTH) {
            return null;
        }
        String upper = compact.toString().toUpperCase(Locale.ROOT);
        for (int i = 0; i < CODE_LENGTH; i++) {
            if (CODE_ALPHABET.indexOf(upper.charAt(i)) < 0) {
                return null;
            }
        }
        return upper;
    }
}
