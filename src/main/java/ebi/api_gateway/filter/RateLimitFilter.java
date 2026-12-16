package ebi.api_gateway.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import ebi.api_gateway.common.response.ApiResponse;
import ebi.api_gateway.config.RateLimitProperties;
import ebi.api_gateway.user.entity.User;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

import java.io.IOException;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.HexFormat;

/**
 * Limits requests per user, or per client IP when unauthenticated. Authentication endpoints
 * have a separate, stricter per-IP budget.
 *
 * Runs inside the security filter chain, after the JWT filter (so the user is known) and
 * before authorization (so rejected requests are counted too). See SecurityConfig.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {

    private static final String AUTH_PATH = "/api/v1/auth/";
    private static final String ACTUATOR_PATH = "/actuator/";
    private static final int IPV6_NETWORK_BYTES = 8;

    private final RateLimitProperties properties;
    private final RateLimiter rateLimiter;
    private final ClientIpResolver clientIpResolver;
    private final ObjectMapper objectMapper;

    /** Health probes and metric scrapes must not compete with client traffic. */
    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        return !properties.isEnabled() || decodedPath(request).startsWith(ACTUATOR_PATH);
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain)
            throws ServletException, IOException {
        boolean authEndpoint = decodedPath(request).startsWith(AUTH_PATH);
        int limit = authEndpoint
                ? properties.getAuthRequestsPerMinute()
                : properties.getDefaultRequestsPerMinute();
        String key = authEndpoint ? "auth:" + ipKey(request) : "api:" + userOrIpKey(request);

        RateLimiter.Decision decision = rateLimiter.tryAcquire(key, limit);
        response.setHeader("X-Rate-Limit-Limit", String.valueOf(limit));
        response.setHeader("X-Rate-Limit-Remaining", String.valueOf(decision.remaining()));

        if (decision.allowed()) {
            filterChain.doFilter(request, response);
            return;
        }
        log.warn("Rate limit exceeded for {}", key);
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(decision.retryAfterSeconds()));
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getWriter(), ApiResponse.error(
                "Rate limit exceeded. Please retry after " + decision.retryAfterSeconds() + " seconds."));
    }

    /** Decoded, so that percent-encoding a letter does not escape the stricter limit. */
    private static String decodedPath(HttpServletRequest request) {
        return UrlPathHelper.defaultInstance.getPathWithinApplication(request);
    }

    private String userOrIpKey(HttpServletRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof User user) {
            return "user:" + user.getId();
        }
        return ipKey(request);
    }

    /** IPv6 clients usually control a whole /64, so they are limited by network. */
    private String ipKey(HttpServletRequest request) {
        String ip = clientIpResolver.resolve(request);
        try {
            if (ip.contains(":") && InetAddress.getByName(ip) instanceof Inet6Address address) {
                byte[] network = Arrays.copyOf(address.getAddress(), IPV6_NETWORK_BYTES);
                return "ip6net:" + HexFormat.of().formatHex(network);
            }
        } catch (UnknownHostException e) {
            log.debug("Unparseable client address, using it verbatim");
        }
        return "ip:" + ip;
    }
}
