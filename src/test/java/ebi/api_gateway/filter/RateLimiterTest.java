package ebi.api_gateway.filter;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimiterTest {

    private final AtomicLong clock = new AtomicLong();
    private final RateLimiter limiter = new RateLimiter(clock::get);

    @Test
    void blocksOnceTheLimitIsUsedAndReportsTheWait() {
        for (int i = 9; i >= 0; i--) {
            assertThat(limiter.tryAcquire("a", 10)).isEqualTo(new RateLimiter.Decision(true, i, 0));
        }
        assertThat(limiter.tryAcquire("a", 10)).isEqualTo(new RateLimiter.Decision(false, 0, 6));
        assertThat(limiter.tryAcquire("b", 10).allowed()).isTrue();
    }

    @Test
    void refillsSteadily() {
        IntStream.range(0, 10).forEach(i -> limiter.tryAcquire("a", 10));
        clock.addAndGet(Duration.ofSeconds(6).plusMillis(1).toNanos());

        assertThat(limiter.tryAcquire("a", 10).allowed()).isTrue();
        assertThat(limiter.tryAcquire("a", 10).allowed()).isFalse();
    }

    @Test
    void neverExceedsTheLimitUnderConcurrency() {
        long allowed = IntStream.range(0, 1000).parallel()
                .filter(i -> limiter.tryAcquire("a", 50).allowed()).count();
        assertThat(allowed).isEqualTo(50);
    }
}
