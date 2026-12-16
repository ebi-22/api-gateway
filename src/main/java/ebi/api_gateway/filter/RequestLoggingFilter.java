package ebi.api_gateway.filter;

import ebi.api_gateway.logging.service.AuditLogService;
import ebi.api_gateway.security.JwtAuthenticationFilter;
import ebi.api_gateway.user.entity.User;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Assigns each request an ID, then logs and audits its outcome.
 * Ordered before Spring Security so that rejected requests (401, 403, 429) are recorded too.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
@RequiredArgsConstructor
public class RequestLoggingFilter extends OncePerRequestFilter {

    /** Response header and request attribute carrying the correlation ID. */
    public static final String REQUEST_ID = "X-Request-ID";

    private static final String MDC_REQUEST_ID = "requestId";

    private final AuditLogService auditLogService;
    private final ClientIpResolver clientIpResolver;

    /** Probes and scrapes arrive every few seconds and would drown the audit trail. */
    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        String uri = request.getRequestURI();
        return uri.startsWith("/actuator/health") || uri.equals("/actuator/prometheus");
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain)
            throws ServletException, IOException {
        String requestId = UUID.randomUUID().toString();
        long startTime = System.nanoTime();
        request.setAttribute(REQUEST_ID, requestId);
        response.setHeader(REQUEST_ID, requestId);
        MDC.put(MDC_REQUEST_ID, requestId);

        boolean completed = false;
        try {
            filterChain.doFilter(request, response);
            completed = true;
        } finally {
            // An escaping exception becomes a 500 only after this filter has returned
            int status = completed ? response.getStatus() : HttpServletResponse.SC_INTERNAL_SERVER_ERROR;
            record(request, requestId, status, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startTime));
            MDC.remove(MDC_REQUEST_ID);
        }
    }

    private void record(HttpServletRequest request, String requestId, int status, long durationMs) {
        // The security context is already cleared here, hence the request attribute
        User user = (User) request.getAttribute(JwtAuthenticationFilter.AUTHENTICATED_USER);
        String clientIp = clientIpResolver.resolve(request);

        log.info("{} {} -> {} ({}ms) user={} ip={}", request.getMethod(), request.getRequestURI(),
                status, durationMs, user == null ? "anonymous" : user.getId(), clientIp);
        auditLogService.log(requestId, user == null ? "anonymous" : user.getEmail(), request.getMethod(),
                request.getRequestURI(), status, clientIp, durationMs);
    }
}
