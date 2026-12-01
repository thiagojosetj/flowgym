package io.github.thiagojosetj.gym.shared.domain;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Random;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IdsTest {

    @Test
    void generatesValidUuidV7WithEmbeddedTimestamp() {
        Instant fixed = Instant.parse("2026-12-01T15:00:00Z");
        Clock clock = Clock.fixed(fixed, ZoneOffset.UTC);

        UUID id = Ids.newUuid(clock);

        assertThat(id.version()).isEqualTo(7);
        assertThat(id.variant()).isEqualTo(2);
        assertThat(id.getMostSignificantBits() >>> 16).isEqualTo(fixed.toEpochMilli());
    }

    @Test
    void rejectsOutOfRangeTimestamp() {
        assertThatThrownBy(() -> Ids.uuidV7(-1L, new Random(1L)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
