package io.github.thiagojosetj.gym.shared.ratelimit;

import io.github.thiagojosetj.gym.shared.ratelimit.PublicRateLimiter.Decision;
import io.github.thiagojosetj.gym.shared.ratelimit.PublicRateLimiter.Scope;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PublicRateLimiterTest {

    @Test
    void enforcesSlidingWindowPerScopeAndClientIpAndRecoversAfterWindow() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-01T12:00:00Z"));
        RateLimitProperties props = new RateLimitProperties(
                true, List.of(), 2, Duration.ofSeconds(60), 3, Duration.ofSeconds(30));
        PublicRateLimiter limiter = new PublicRateLimiter(props, clock);

        assertThat(limiter.tryConsume(Scope.AUTH, "10.0.0.1").allowed()).isTrue();
        clock.advance(Duration.ofSeconds(10));
        assertThat(limiter.tryConsume(Scope.AUTH, "10.0.0.1").allowed()).isTrue();

        Decision blocked = limiter.tryConsume(Scope.AUTH, "10.0.0.1");
        assertThat(blocked.allowed()).isFalse();
        assertThat(blocked.retryAfterSeconds()).isEqualTo(50L);

        // Different IP and different scope remain isolated
        assertThat(limiter.tryConsume(Scope.AUTH, "10.0.0.2").allowed()).isTrue();
        assertThat(limiter.tryConsume(Scope.PUBLIC_SHARE, "10.0.0.1").allowed()).isTrue();

        // Advance past the oldest AUTH timestamp (60s window from t=0)
        clock.advance(Duration.ofSeconds(50));
        assertThat(limiter.tryConsume(Scope.AUTH, "10.0.0.1").allowed()).isTrue();
    }

    @Test
    void allowsUnlimitedRequestsWhenDisabledAndRejectsInvalidProperties() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-01T12:00:00Z"));
        RateLimitProperties disabled = new RateLimitProperties(
                false, List.of(), 1, Duration.ofSeconds(10), 1, Duration.ofSeconds(10));
        PublicRateLimiter limiter = new PublicRateLimiter(disabled, clock);

        for (int i = 0; i < 10; i++) {
            assertThat(limiter.tryConsume(Scope.AUTH, "127.0.0.1").allowed()).isTrue();
        }

        assertThatThrownBy(() -> new RateLimitProperties(
                true, List.of(), 0, Duration.ofSeconds(10), 1, Duration.ofSeconds(10)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RateLimitProperties(
                true, List.of(), 1, Duration.ZERO, 1, Duration.ofSeconds(10)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RateLimitProperties(
                true, List.of("not-an-ip"), 1, Duration.ofSeconds(10), 1, Duration.ofSeconds(10)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static final class MutableClock extends Clock {
        private final AtomicReference<Instant> now;

        private MutableClock(Instant initial) {
            this.now = new AtomicReference<>(initial);
        }

        void advance(Duration duration) {
            now.updateAndGet(t -> t.plus(duration));
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now.get();
        }
    }
}
