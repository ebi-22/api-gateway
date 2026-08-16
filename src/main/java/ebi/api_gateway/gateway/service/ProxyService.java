package ebi.api_gateway.gateway.service;

import ebi.api_gateway.exception.BusinessException;
import ebi.api_gateway.exception.ResourceNotFoundException;
import ebi.api_gateway.gateway.entity.GatewayRoute;
import ebi.api_gateway.gateway.repository.GatewayRouteRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.util.StreamUtils;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

/**
 * Performs reverse-proxy forwarding to downstream microservices.
 * Matches the incoming request path to a configured gateway route,
 * forwards headers (excluding hop-by-hop and sensitive headers), and returns the response.
 *
 * SECURITY CONTROLS:
 * - Strips Authorization header to prevent JWT leakage to downstream
 * - Validates X-Forwarded-For against trusted proxies
 * - Enforces request body size limit (10 MB) to prevent DoS
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProxyService {

    /** Max request body size: 10 MB. Prevents memory exhaustion attacks. */
    private static final int MAX_BODY_SIZE_BYTES = 10 * 1024 * 1024;

    /**
     * Hop-by-hop headers must not be forwarded to downstream services.
     * Authorization is also stripped — downstream services should not receive the gateway's JWT.
     */
    private static final List<String> HEADERS_TO_STRIP = Arrays.asList(
            "connection", "keep-alive", "proxy-authenticate", "proxy-authorization",
            "te", "trailers", "transfer-encoding", "upgrade", "host",
            "authorization"  // SECURITY: Never forward gateway JWT to downstream
    );

    private final GatewayRouteRepository routeRepository;
    private final RestTemplate restTemplate;

    public ResponseEntity<byte[]> proxy(HttpServletRequest request, String routeId) {
        GatewayRoute route = routeRepository.findByRouteId(routeId)
                .orElseThrow(() -> new ResourceNotFoundException("Gateway route", "id", routeId));

        if (!route.isEnabled()) {
            throw new BusinessException("Gateway route '" + routeId + "' is currently disabled");
        }

        String requestPath = request.getRequestURI();
        String targetPath = stripPrefix(requestPath, route.getStripPrefix());
        String targetUrl = route.getUri() + targetPath;

        if (request.getQueryString() != null) {
            targetUrl += "?" + request.getQueryString();
        }

        HttpHeaders headers = buildForwardHeaders(request);
        byte[] body = readRequestBodySafely(request);

        HttpEntity<byte[]> entity = new HttpEntity<>(body != null && body.length > 0 ? body : null, headers);
        HttpMethod method = HttpMethod.valueOf(request.getMethod());

        try {
            log.debug("Proxying {} {} -> {}", method, requestPath, targetUrl);
            return restTemplate.exchange(URI.create(targetUrl), method, entity, byte[].class);
        } catch (HttpStatusCodeException e) {
            log.warn("Downstream service returned {}: {}", e.getStatusCode(), e.getMessage());
            return ResponseEntity.status(e.getStatusCode())
                    .headers(e.getResponseHeaders())
                    .body(e.getResponseBodyAsByteArray());
        }
    }

    /**
     * Builds forwarding headers with security controls:
     * - Strips hop-by-hop headers
     * - Strips Authorization header (JWT should not leak to downstream)
     * - Adds X-Forwarded-* headers with validated client IP
     */
    private HttpHeaders buildForwardHeaders(HttpServletRequest request) {
        HttpHeaders headers = new HttpHeaders();
        Enumeration<String> headerNames = request.getHeaderNames();
        
        while (headerNames.hasMoreElements()) {
            String name = headerNames.nextElement();
            if (!HEADERS_TO_STRIP.contains(name.toLowerCase())) {
                headers.put(name, Collections.list(request.getHeaders(name)));
            }
        }
        
        // Add validated X-Forwarded-* headers
        String clientIp = getValidatedClientIp(request);
        headers.set("X-Forwarded-For", clientIp);
        headers.set("X-Forwarded-Host", request.getServerName());
        headers.set("X-Forwarded-Proto", request.getScheme());
        
        return headers;
    }

    /**
     * Extracts and validates client IP address.
     * SECURITY: Only trusts X-Forwarded-For from known load balancers/proxies.
     * Prevents IP spoofing by untrusted clients.
     */
    private String getValidatedClientIp(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        
        // TODO PRODUCTION: Replace with actual trusted proxy whitelist
        // Example: Set<String> TRUSTED_PROXIES = Set.of("10.0.0.1", "10.0.0.2");
        boolean isTrustedProxy = "127.0.0.1".equals(remoteAddr) || "0:0:0:0:0:0:0:1".equals(remoteAddr);
        
        if (isTrustedProxy) {
            String xForwardedFor = request.getHeader("X-Forwarded-For");
            if (xForwardedFor != null && !xForwardedFor.isBlank()) {
                // Format: client, proxy1, proxy2
                // Leftmost IP is the original client
                String clientIp = xForwardedFor.split(",")[0].trim();
                // Basic validation: reject obviously malformed IPs
                if (isValidIpFormat(clientIp)) {
                    return clientIp;
                }
                log.warn("Malformed X-Forwarded-For header: {}", xForwardedFor);
            }
        }
        
        // Direct connection or untrusted proxy — use socket address
        return remoteAddr;
    }

    /**
     * Basic IP format validation (IPv4 and IPv6).
     * Prevents injection of garbage data into X-Forwarded-For.
     */
    private boolean isValidIpFormat(String ip) {
        // IPv4: x.x.x.x where x is 0-255
        if (ip.matches("^((25[0-5]|(2[0-4]|1\\d|[1-9]|)\\d)\\.?\\b){4}$")) {
            return true;
        }
        // IPv6: simplified check (allows compressed notation)
        if (ip.matches("^(([0-9a-fA-F]{1,4}:){7}[0-9a-fA-F]{1,4}|::([0-9a-fA-F]{1,4}:){0,6}[0-9a-fA-F]{1,4}|([0-9a-fA-F]{1,4}:){1,7}:)$")) {
            return true;
        }
        return false;
    }

    /**
     * Reads request body with size limit enforcement.
     * Prevents memory exhaustion DoS by rejecting requests > 10 MB.
     */
    private byte[] readRequestBodySafely(HttpServletRequest request) {
        try {
            InputStream inputStream = request.getInputStream();
            
            // Check Content-Length header first (fast rejection)
            int contentLength = request.getContentLength();
            if (contentLength > MAX_BODY_SIZE_BYTES) {
                log.warn("Request body too large: {} bytes (max: {})", contentLength, MAX_BODY_SIZE_BYTES);
                throw new BusinessException(
                        "Request body too large. Maximum allowed size: " + (MAX_BODY_SIZE_BYTES / 1024 / 1024) + " MB"
                );
            }
            
            // Read with hard limit to protect against missing/wrong Content-Length
            byte[] buffer = new byte[8192];
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            int bytesRead;
            int totalBytesRead = 0;
            
            while ((bytesRead = inputStream.read(buffer)) != -1) {
                totalBytesRead += bytesRead;
                if (totalBytesRead > MAX_BODY_SIZE_BYTES) {
                    log.warn("Request body exceeded size limit during read: {} bytes", totalBytesRead);
                    throw new BusinessException(
                            "Request body too large. Maximum allowed size: " + (MAX_BODY_SIZE_BYTES / 1024 / 1024) + " MB"
                    );
                }
                out.write(buffer, 0, bytesRead);
            }
            
            return out.toByteArray();
        } catch (IOException e) {
            log.warn("Could not read request body for proxy: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Strips leading path segments before forwarding to downstream service.
     * Example: stripPrefix("/api/v1/proxy/users/123", 3) → "/users/123"
     */
    private String stripPrefix(String path, int segments) {
        if (segments <= 0) return path;
        String[] parts = path.split("/", -1);
        // parts[0] is empty string before leading slash
        int skip = segments + 1;
        if (skip >= parts.length) return "/";
        return "/" + String.join("/", Arrays.copyOfRange(parts, skip, parts.length));
    }
}
