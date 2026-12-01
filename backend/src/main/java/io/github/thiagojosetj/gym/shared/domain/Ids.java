package io.github.thiagojosetj.gym.shared.domain;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.Objects;
import java.util.Random;
import java.util.UUID;

/**
 * Generates RFC 9562 UUID v7 identifiers ordered by creation timestamp for PostgreSQL B-tree locality.
 */
public final class Ids {

    private static final SecureRandom RANDOM = new SecureRandom();

    private Ids() {
    }

    public static UUID newUuid(Clock clock) {
        Objects.requireNonNull(clock, "clock");
        return uuidV7(clock.millis(), RANDOM);
    }

    public static UUID newUuid() {
        return uuidV7(System.currentTimeMillis(), RANDOM);
    }

    static UUID uuidV7(long epochMillis, Random random) {
        if (epochMillis < 0 || epochMillis > 0xFFFF_FFFF_FFFFL) {
            throw new IllegalArgumentException("Timestamp out of UUIDv7 range: " + epochMillis);
        }
        long msb = epochMillis << 16;
        msb |= 0x7000L;
        msb |= random.nextInt(1 << 12);

        long lsb = random.nextLong();
        lsb &= 0x3FFF_FFFF_FFFF_FFFFL;
        lsb |= 0x8000_0000_0000_0000L;
        return new UUID(msb, lsb);
    }
}
