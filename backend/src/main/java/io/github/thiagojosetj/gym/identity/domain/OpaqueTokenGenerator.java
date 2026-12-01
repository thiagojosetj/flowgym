package io.github.thiagojosetj.gym.identity.domain;

import java.security.SecureRandom;
import java.util.Base64;

/**
 * Generates high-entropy URL-safe opaque tokens (256 bits).
 */
public final class OpaqueTokenGenerator {

    private static final int BYTE_LENGTH = 32;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();

    private OpaqueTokenGenerator() {
    }

    public static String nextToken() {
        byte[] bytes = new byte[BYTE_LENGTH];
        RANDOM.nextBytes(bytes);
        return ENCODER.encodeToString(bytes);
    }
}
