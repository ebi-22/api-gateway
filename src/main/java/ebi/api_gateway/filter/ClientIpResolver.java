package ebi.api_gateway.filter;

import ebi.api_gateway.config.ClientIpProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The single place that decides a request's client IP.
 *
 * X-Forwarded-For is only read when the connection comes from a trusted proxy, and is walked
 * from the right: each proxy appends the address it saw, so the first untrusted address from
 * the right is the client. Anything further left was supplied by the client and can be forged.
 */
@Component
public class ClientIpResolver {

    private static final String FORWARDED_FOR = "X-Forwarded-For";
    private static final String OCTET = "(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)";
    /** Admits IP literals only, so that parsing never triggers a DNS lookup. */
    private static final Pattern IP_LITERAL = Pattern.compile(
            "(" + OCTET + "\\.){3}" + OCTET + "|(?=[^:]*:[^:]*:)[0-9a-fA-F:.]{2,45}");

    private final List<IpAddressMatcher> trustedProxies;

    public ClientIpResolver(ClientIpProperties properties) {
        this.trustedProxies = properties.getTrustedProxies().stream()
                .map(String::trim)
                .filter(proxy -> !proxy.isEmpty())
                .map(IpAddressMatcher::new)
                .toList();
    }

    public String resolve(HttpServletRequest request) {
        String client = request.getRemoteAddr();
        if (!isTrustedProxy(client)) {
            return client;
        }
        // Repeated headers are equivalent to one comma-separated list
        String forwardedFor = String.join(",", Collections.list(request.getHeaders(FORWARDED_FOR)));
        String[] hops = forwardedFor.split(",");
        for (int i = hops.length - 1; i >= 0; i--) {
            String hop = hops[i].trim();
            if (!IP_LITERAL.matcher(hop).matches()) {
                return client;
            }
            client = hop;
            if (!isTrustedProxy(hop)) {
                return client;
            }
        }
        return client;
    }

    public boolean isFromTrustedProxy(HttpServletRequest request) {
        return isTrustedProxy(request.getRemoteAddr());
    }

    private boolean isTrustedProxy(String ip) {
        try {
            return trustedProxies.stream().anyMatch(proxy -> proxy.matches(ip));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
