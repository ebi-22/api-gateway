package ebi.api_gateway.filter;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Token-bucket rate limiter: allows bursts up to the per-minute limit and refills steadily.
 *
 * State is held in memory and is per instance: with N instances behind a load balancer the
 * effective limit is up to N times the configured one. Use a shared store if that matters.
 */
@Component
public class RateLimiter {

    private static final double NANOS_PER_MINUTE = Duration.ofMinutes(1).toNanos();
    private static final int MAX_TRACKED_CLIENTS = 100_000;

    private final Ticker ticker;
    private final Cache<String, Bucket> buckets;

    public record Decision(boolean allowed, int remaining, long retryAfterSeconds) {
    }

    @Autowired
    public RateLimiter() {
        this(Ticker.systemTicker());
    }

    RateLimiter(Ticker ticker) {
        this.ticker = ticker;
        // A bucket idle for a minute is full again, so dropping it loses nothing
        this.buckets = Caffeine.newBuilder()
                .expireAfterAccess(Duration.ofMinutes(1))
                .maximumSize(MAX_TRACKED_CLIENTS)
                .ticker(ticker)
                .build();
    }

    public Decision tryAcquire(String key, int requestsPerMinute) {
        long now = ticker.read();
        return buckets.get(key, k -> new Bucket(requestsPerMinute, now)).tryConsume(requestsPerMinute, now);
    }

    private static final class Bucket {
        private double tokens;
        private long updatedAt;

        private Bucket(int capacity, long now) {
            this.tokens = capacity;
            this.updatedAt = now;
        }

        private synchronized Decision tryConsume(int capacity, long now) {
            double tokensPerNano = capacity / NANOS_PER_MINUTE;
            // Threads may arrive out of order, so elapsed time can be slightly negative
            long elapsed = Math.max(0, now - updatedAt);
            tokens = Math.min(capacity, tokens + elapsed * tokensPerNano);
            updatedAt += elapsed;

            if (tokens >= 1) {
                tokens -= 1;
                return new Decision(true, (int) tokens, 0);
            }
            double waitNanos = (1 - tokens) / tokensPerNano;
            return new Decision(false, 0, (long) Math.ceil(waitNanos / Duration.ofSeconds(1).toNanos()));
        }
    }
}
