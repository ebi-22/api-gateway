package ebi.api_gateway.gateway.service;

import ebi.api_gateway.config.ProxyProperties;
import ebi.api_gateway.exception.BusinessException;
import ebi.api_gateway.exception.GatewayException;
import ebi.api_gateway.exception.ResourceNotFoundException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.hc.core5.http.ConnectionRequestTimeoutException;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.ClientHttpRequest;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StreamUtils;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.util.Arrays;
import java.util.Set;

/**
 * Relays requests to downstream services.
 *
 * Request bodies are buffered up to a limit; responses are streamed, so their size does not
 * affect the gateway's memory. Each route has a circuit breaker that fails fast while its
 * service is down.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProxyService {

    private static final int BUFFER_SIZE = 8192;

    /** A 500 may concern one bad request, but these say the service itself is unavailable. */
    private static final Set<Integer> UNAVAILABLE_STATUSES = Set.of(502, 503, 504);

    private final RouteResolver routeResolver;
    private final ProxyHeaders proxyHeaders;
    private final ProxyProperties properties;
    private final HttpComponentsClientHttpRequestFactory requestFactory;
    private final CircuitBreakerRegistry circuitBreakers;

    public void proxy(HttpServletRequest request, HttpServletResponse response, String routeId) throws IOException {
        String path = request.getRequestURI();
        RouteResolver.Route route = routeResolver.resolve(path, routeId)
                .orElseThrow(() -> new ResourceNotFoundException("No gateway route matches this path"));
        if (!route.enabled()) {
            throw new GatewayException(HttpStatus.SERVICE_UNAVAILABLE, "This service is currently disabled");
        }

        ClientHttpRequest outbound = requestFactory.createRequest(
                targetUri(route, path, request.getQueryString()), HttpMethod.valueOf(request.getMethod()));
        outbound.getHeaders().putAll(proxyHeaders.forRequest(request));
        byte[] body = readBody(request);
        if (body.length > 0) {
            StreamUtils.copy(body, outbound.getBody());
        }
        exchange(route, outbound, response);
    }

    private void exchange(RouteResolver.Route route, ClientHttpRequest outbound,
                          HttpServletResponse response) throws IOException {
        CircuitBreaker circuitBreaker = circuitBreakers.circuitBreaker(route.routeId());
        if (!circuitBreaker.tryAcquirePermission()) {
            throw new GatewayException(HttpStatus.SERVICE_UNAVAILABLE, "The service is temporarily unavailable");
        }

        try (Reply reply = send(circuitBreaker, outbound)) {
            relay(reply, response);
        } catch (GatewayException e) {
            log.warn("Route '{}' failed: {} ({})", route.routeId(), e.getMessage(), String.valueOf(e.getCause()));
            throw e;
        }
    }

    /** A downstream response whose first chunk has already arrived. */
    private record Reply(ClientHttpResponse response, InputStream body, byte[] buffer, int bytesRead)
            implements AutoCloseable {
        @Override
        public void close() {
            response.close();
        }
    }

    /**
     * Sends the request and reports the result to the circuit breaker. The first chunk is read
     * here, before the client's response is touched, so that failures still yield a clean error.
     */
    private Reply send(CircuitBreaker circuitBreaker, ClientHttpRequest outbound) {
        long start = circuitBreaker.getCurrentTimestamp();
        ClientHttpResponse response = null;
        try {
            response = outbound.execute();
            InputStream body = response.getBody();
            byte[] buffer = new byte[BUFFER_SIZE];
            int bytesRead = body.read(buffer);
            recordOutcome(circuitBreaker, start, response.getStatusCode().value());
            return new Reply(response, body, buffer, bytesRead);
        } catch (IOException | RuntimeException e) {
            circuitBreaker.onError(elapsed(circuitBreaker, start), circuitBreaker.getTimestampUnit(), e);
            if (response != null) {
                response.close();
            }
            throw e instanceof IOException io ? toGatewayException(io) : (RuntimeException) e;
        }
    }

    private void relay(Reply reply, HttpServletResponse response) throws IOException {
        response.setStatus(reply.response().getStatusCode().value());
        proxyHeaders.forResponse(reply.response().getHeaders())
                .forEach((name, values) -> values.forEach(value -> response.addHeader(name, value)));

        OutputStream out = response.getOutputStream();
        for (int read = reply.bytesRead(); read != -1; read = reply.body().read(reply.buffer())) {
            out.write(reply.buffer(), 0, read);
            // Commits the response: a later failure then aborts the connection rather than
            // appending an error document to a partial body
            out.flush();
        }
    }

    private static void recordOutcome(CircuitBreaker circuitBreaker, long start, int status) {
        long duration = elapsed(circuitBreaker, start);
        if (UNAVAILABLE_STATUSES.contains(status)) {
            circuitBreaker.onError(duration, circuitBreaker.getTimestampUnit(),
                    new IOException("Downstream returned " + status));
        } else {
            circuitBreaker.onSuccess(duration, circuitBreaker.getTimestampUnit());
        }
    }

    private static long elapsed(CircuitBreaker circuitBreaker, long start) {
        return circuitBreaker.getCurrentTimestamp() - start;
    }

    private static GatewayException toGatewayException(IOException e) {
        if (e instanceof ConnectionRequestTimeoutException) {
            return new GatewayException(HttpStatus.SERVICE_UNAVAILABLE, "The service is overloaded", e);
        }
        // Connect timeouts extend SocketTimeoutException, but nothing was sent in that case
        boolean connected = !(e instanceof ConnectException)
                && !(e instanceof org.apache.hc.client5.http.ConnectTimeoutException);
        if (connected && e instanceof SocketTimeoutException) {
            return new GatewayException(HttpStatus.GATEWAY_TIMEOUT, "The service did not respond in time", e);
        }
        return new GatewayException(HttpStatus.BAD_GATEWAY, "The service could not be reached", e);
    }

    private static URI targetUri(RouteResolver.Route route, String path, String query) {
        String target = route.uri() + stripPrefix(path, route.stripPrefix()) + (query == null ? "" : "?" + query);
        try {
            return URI.create(target);
        } catch (IllegalArgumentException e) {
            throw new BusinessException("The request URL contains illegal characters");
        }
    }

    /** Example: stripPrefix("/api/v1/proxy/users/123", 3) returns "/users/123". */
    static String stripPrefix(String path, int segments) {
        if (segments <= 0) {
            return path;
        }
        String[] parts = path.split("/", -1);
        // parts[0] is the empty string before the leading slash
        int skip = segments + 1;
        return skip >= parts.length ? "/" : "/" + String.join("/", Arrays.copyOfRange(parts, skip, parts.length));
    }

    private byte[] readBody(HttpServletRequest request) {
        int limit = Math.toIntExact(properties.maxRequestBody().toBytes());
        if (request.getContentLengthLong() > limit) {
            throw bodyTooLarge();
        }
        byte[] body;
        try {
            // One extra byte reveals an oversized body sent without a Content-Length
            body = request.getInputStream().readNBytes(limit + 1);
        } catch (IOException e) {
            // Never forward a body that was only partially received
            throw new BusinessException("The request body could not be read");
        }
        if (body.length > limit) {
            throw bodyTooLarge();
        }
        return body;
    }

    private GatewayException bodyTooLarge() {
        return new GatewayException(HttpStatus.PAYLOAD_TOO_LARGE,
                "Request body too large. Maximum allowed size: " + properties.maxRequestBody().toMegabytes() + " MB");
    }
}
