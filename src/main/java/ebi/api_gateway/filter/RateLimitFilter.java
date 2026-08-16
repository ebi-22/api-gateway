package ebi.api_gateway.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import ebi.api_gateway.common.response.ApiResponse;
import ebi.api_gateway.config.RateLimitProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe sliding-window rate limiter (per IP + per authenticated user).
 * Uses an in-memory ConcurrentHashMap with automatic cleanup — suitable for single-node deployment.
 * For multi-node horizontal scaling, replace with Redis-backed implementation.
 *
 * SECURITY: Only trusts X-Forwarded-For if the request comes from a known proxy/load balancer.
 */
@Slf4j
@Component
@Order(1)
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimitProperties rateLimitProperties;
    private final ObjectMapper objectMapper;

    private final ConcurrentHashMap<String, WindowCounter> counters = new ConcurrentHashMap<>();
    private final ScheduledExecutorService cleanupExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "rate-limit-cleanup");
        t.setDaemon(true);
        return t;
    });

    public RateLimitFilter(RateLimitProperties rateLimitProperties, ObjectMapper objectMapper) {
        this.rateLimitProperties = rateLimitProperties;
        this.objectMapper = objectMapper;
        // Cleanup stale counters every 2 minutes to prevent memory leak
        cleanupExecutor.scheduleAtFixedRate(this::cleanupStaleCounters, 2, 2, TimeUnit.MINUTES);
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain)
            throws ServletException, IOException {

        if (!rateLimitProperties.isEnabled()) {
            filterChain.doFilter(request, response);
            return;
        }

        String key = resolveKey(request);
        int limit = resolveLimit(request);

        WindowCounter counter = counters.computeIfAbsent(key, k -> new WindowCounter());
        int remaining = counter.incrementAndGet(limit);

        if (remaining < 0) {
            log.warn("Rate limit exceeded for key: {}", key);
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setHeader("X-Rate-Limit-Limit", String.valueOf(limit));
            response.setHeader("X-Rate-Limit-Remaining", "0");
            response.setHeader("Retry-After", "60");
            objectMapper.writeValue(response.getWriter(),
                    ApiResponse.error("Rate limit exceeded. Please retry after 60 seconds."));
            return;
        }

        response.setHeader("X-Rate-Limit-Limit", String.valueOf(limit));
        response.setHeader("X-Rate-Limit-Remaining", String.valueOf(remaining));
        filterChain.doFilter(request, response);
    }

    private String resolveKey(HttpServletRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())) {
            return "user:" + auth.getName();
        }
        return "ip:" + getClientIp(request);
    }

    private int resolveLimit(HttpServletRequest request) {
        if (request.getRequestURI().startsWith("/api/v1/auth/")) {
            return rateLimitProperties.getAuthRequestsPerMinute();
        }
        return rateLimitProperties.getDefaultRequestsPerMinute();
    }

    /**
     * Extracts client IP with X-Forwarded-For validation.
     * SECURITY: Only trusts X-Forwarded-For from known proxies to prevent spoofing.
     * In production, configure a whitelist of trusted proxy IPs.
     */
    private String getClientIp(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        
        // TODO PRODUCTION: Replace with actual trusted proxy check
        // Example: if (TRUSTED_PROXIES.contains(remoteAddr)) { ... }
        boolean isTrustedProxy = "127.0.0.1".equals(remoteAddr) || "0:0:0:0:0:0:0:1".equals(remoteAddr);
        
        if (isTrustedProxy) {
            String xForwardedFor = request.getHeader("X-Forwarded-For");
            if (xForwardedFor != null && !xForwardedFor.isBlank()) {
                // X-Forwarded-For format: client, proxy1, proxy2
                // The leftmost IP is the original client
                return xForwardedFor.split(",")[0].trim();
            }
        }
        
        // Direct connection or untrusted proxy — use socket remote address
        return remoteAddr;
    }

    /**
     * Removes counters that haven't been accessed in the last 5 minutes.
     * Prevents unbounded memory growth in long-running applications.
     */
    private void cleanupStaleCounters() {
        try {
            long cutoff = System.currentTimeMillis() - TimeUnit.MINUTES.toMillis(5);
            int before = counters.size();
            counters.entrySet().removeIf(entry -> entry.getValue().isStale(cutoff));
            int removed = before - counters.size();
            if (removed > 0) {
                log.debug("Cleaned up {} stale rate limit counters", removed);
            }
        } catch (Exception e) {
            log.error("Rate limit cleanup failed: {}", e.getMessage(), e);
        }
    }

    /**
     * Thread-safe sliding 1-minute window counter.
     * Uses AtomicLong and AtomicInteger for lock-free concurrency.
     */
    private static class WindowCounter {
        private static final long WINDOW_MS = 60_000L;
        private final AtomicLong windowStart = new AtomicLong(System.currentTimeMillis());
        private final AtomicInteger count = new AtomicInteger(0);
        private final AtomicLong lastAccess = new AtomicLong(System.currentTimeMillis());

        /**
         * Thread-safe increment with automatic window reset.
         * Returns remaining capacity (negative means limit exceeded).
         */
        int incrementAndGet(int limit) {
            long now = System.currentTimeMillis();
            lastAccess.set(now);
            
            long currentWindowStart = windowStart.get();
            if (now - currentWindowStart > WINDOW_MS) {
                // Window expired — reset atomically
                if (windowStart.compareAndSet(currentWindowStart, now)) {
                    count.set(1);
                    return limit - 1;
                }
                // Another thread reset the window — fall through to normal increment
            }
            
            int current = count.incrementAndGet();
            return limit - current;
        }

        boolean isStale(long cutoffTimestamp) {
            return lastAccess.get() < cutoffTimestamp;
        }
    }

    @Override
    public void destroy() {
        cleanupExecutor.shutdown();
        try {
            if (!cleanupExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                cleanupExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            cleanupExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
        super.destroy();
    }
}
