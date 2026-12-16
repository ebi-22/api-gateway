package ebi.api_gateway.gateway.service;

import ebi.api_gateway.filter.ClientIpResolver;
import ebi.api_gateway.filter.RequestLoggingFilter;
import ebi.api_gateway.user.entity.Role;
import ebi.api_gateway.user.entity.User;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Decides which headers cross the gateway in each direction.
 *
 * Downstream services can trust X-Auth-* and X-Forwarded-* because client-supplied values are
 * always dropped. That holds only if those services are unreachable except via the gateway.
 */
@Component
@RequiredArgsConstructor
class ProxyHeaders {

    static final String USER_ID = "X-Auth-User-Id";
    static final String USER_ROLES = "X-Auth-Roles";

    private static final String FORWARDED_PROTO = "X-Forwarded-Proto";

    /** Meaningful for a single connection only (RFC 9110, section 7.6.1). */
    private static final Set<String> HOP_BY_HOP = Set.of(
            "connection", "keep-alive", "proxy-connection", "proxy-authenticate", "proxy-authorization",
            "te", "trailer", "transfer-encoding", "upgrade");

    /** The gateway's JWT must not leak, and the client recomputes the remaining three. */
    private static final Set<String> NOT_FORWARDED = Set.of(
            "authorization", "host", "content-length", "expect", "forwarded", "x-real-ip", "x-request-id");
    private static final List<String> NOT_FORWARDED_PREFIXES = List.of("x-forwarded-", "x-auth-");

    /** Set by the gateway itself; a second copy would be contradictory (CORS) or misleading. */
    private static final List<String> NOT_RETURNED_PREFIXES =
            List.of("access-control-", "x-rate-limit-", "x-request-id");

    private final ClientIpResolver clientIpResolver;

    HttpHeaders forRequest(HttpServletRequest request) {
        Set<String> connectionHeaders = connectionHeaders(Collections.list(request.getHeaders(HttpHeaders.CONNECTION)));
        HttpHeaders headers = new HttpHeaders();
        for (String name : Collections.list(request.getHeaderNames())) {
            String key = name.toLowerCase(Locale.ROOT);
            if (!connectionHeaders.contains(key) && !NOT_FORWARDED.contains(key)
                    && !startsWithAny(key, NOT_FORWARDED_PREFIXES)) {
                headers.put(name, Collections.list(request.getHeaders(name)));
            }
        }

        headers.set("X-Forwarded-For", clientIpResolver.resolve(request));
        headers.set(FORWARDED_PROTO, protocol(request));
        String host = request.getHeader(HttpHeaders.HOST);
        headers.set("X-Forwarded-Host", host == null ? request.getServerName() : host);
        headers.set(RequestLoggingFilter.REQUEST_ID,
                String.valueOf(request.getAttribute(RequestLoggingFilter.REQUEST_ID)));

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof User user) {
            headers.set(USER_ID, String.valueOf(user.getId()));
            headers.set(USER_ROLES, user.getRoles().stream().map(Role::getName).sorted()
                    .collect(Collectors.joining(",")));
        }
        return headers;
    }

    HttpHeaders forResponse(HttpHeaders downstream) {
        Set<String> connectionHeaders = connectionHeaders(downstream.getOrEmpty(HttpHeaders.CONNECTION));
        HttpHeaders headers = new HttpHeaders();
        downstream.forEach((name, values) -> {
            String key = name.toLowerCase(Locale.ROOT);
            if (!connectionHeaders.contains(key) && !startsWithAny(key, NOT_RETURNED_PREFIXES)) {
                headers.put(name, values);
            }
        });
        return headers;
    }

    /** TLS usually ends at the load balancer, so only it knows the original scheme. */
    private String protocol(HttpServletRequest request) {
        String forwarded = request.getHeader(FORWARDED_PROTO);
        boolean usable = "https".equalsIgnoreCase(forwarded) || "http".equalsIgnoreCase(forwarded);
        return usable && clientIpResolver.isFromTrustedProxy(request)
                ? forwarded.toLowerCase(Locale.ROOT) : request.getScheme();
    }

    /** The standard hop-by-hop headers plus any that the Connection header nominates. */
    private static Set<String> connectionHeaders(Collection<String> connectionValues) {
        Set<String> names = new HashSet<>(HOP_BY_HOP);
        for (String value : connectionValues) {
            for (String name : value.split(",")) {
                names.add(name.trim().toLowerCase(Locale.ROOT));
            }
        }
        return names;
    }

    private static boolean startsWithAny(String value, List<String> prefixes) {
        return prefixes.stream().anyMatch(value::startsWith);
    }
}
