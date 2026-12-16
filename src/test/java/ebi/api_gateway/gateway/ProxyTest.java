package ebi.api_gateway.gateway;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import ebi.api_gateway.gateway.service.RoutesChangedEvent;
import ebi.api_gateway.support.PostgresIntegrationTest;
import ebi.api_gateway.user.entity.User;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Exercises the proxy over real sockets against a real downstream server. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {"gateway.response-timeout=1s", "gateway.max-request-body=1MB"})
class ProxyTest extends PostgresIntegrationTest {

    private record Received(String method, String uri, Map<String, List<String>> headers, String body) {
        String header(String name) {
            List<String> values = headers.get(name);
            return values == null ? null : String.join(",", values);
        }
    }

    private interface Reply {
        void send(HttpExchange exchange) throws IOException;
    }

    @LocalServerPort
    private int port;
    @Autowired
    private CircuitBreakerRegistry circuitBreakers;
    @Autowired
    private ApplicationEventPublisher events;
    @Autowired
    private TransactionTemplate transaction;

    private final HttpClient client = HttpClient.newHttpClient();
    private final AtomicReference<Received> received = new AtomicReference<>();
    private volatile Reply reply = exchange -> respond(exchange, 200, "ok");
    private HttpServer downstream;
    private User user;

    @BeforeEach
    void startDownstream() throws IOException {
        downstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        downstream.setExecutor(Executors.newCachedThreadPool());
        downstream.createContext("/", exchange -> {
            received.set(new Received(exchange.getRequestMethod(), exchange.getRequestURI().toString(),
                    Map.copyOf(exchange.getRequestHeaders()),
                    new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
            reply.send(exchange);
        });
        downstream.start();
        routeUsersTo("http://127.0.0.1:" + downstream.getAddress().getPort());
        circuitBreakers.getAllCircuitBreakers().forEach(CircuitBreaker::reset);
        user = createUser("ada@example.com", "ROLE_USER");
    }

    @AfterEach
    void stopDownstream() {
        downstream.stop(0);
        jdbc.update("UPDATE gateway_routes SET enabled = TRUE");
    }

    @Test
    void routesByPathPatternAndStripsThePrefix() throws Exception {
        HttpResponse<String> response = send(request("/users/1%20a?q=x%26y&q=z"));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("ok");
        assertThat(received.get().uri()).isEqualTo("/users/1%20a?q=x%26y&q=z");
    }

    @Test
    void stillRoutesByRouteId() throws Exception {
        send(request("/user-service/1"));
        assertThat(received.get().uri()).isEqualTo("/user-service/1");
    }

    @Test
    void requiresAuthentication() throws Exception {
        HttpResponse<String> response = send(HttpRequest.newBuilder(url("/users/1")));
        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(received.get()).isNull();
    }

    @Test
    void forwardsPatchFormAndMultipartBodiesIntact() throws Exception {
        for (String contentType : List.of("application/json", "application/x-www-form-urlencoded",
                "multipart/form-data; boundary=b")) {
            String body = "--b\r\nContent-Disposition: form-data; name=\"a\"\r\n\r\n1\r\n--b--\r\n";
            for (String method : List.of("POST", "PUT", "PATCH")) {
                send(request("/users").header("Content-Type", contentType)
                        .method(method, BodyPublishers.ofString(body)));
                assertThat(received.get().method()).isEqualTo(method);
                assertThat(received.get().body()).isEqualTo(body);
                assertThat(received.get().header("Content-type")).isEqualTo(contentType);
            }
        }
    }

    @Test
    void replacesIdentityHeadersAndWithholdsTheToken() throws Exception {
        send(request("/users").header("X-Auth-User-Id", "999").header("X-Auth-Roles", "ROLE_ADMIN")
                .header("X-Auth-Other", "x").header("Forwarded", "for=1.1.1.1").header("X-Custom", "kept"));

        Received request = received.get();
        assertThat(request.header("X-auth-user-id")).isEqualTo(String.valueOf(user.getId()));
        assertThat(request.header("X-auth-roles")).isEqualTo("ROLE_USER");
        assertThat(request.header("X-auth-other")).isNull();
        assertThat(request.header("Forwarded")).isNull();
        assertThat(request.header("Authorization")).isNull();
        assertThat(request.header("X-custom")).isEqualTo("kept");
        assertThat(request.header("X-forwarded-for")).isEqualTo("127.0.0.1");
        assertThat(request.header("X-request-id")).hasSize(36);
    }

    @Test
    void relaysErrorsRedirectsAndHeadersUnchanged() throws Exception {
        reply = exchange -> {
            exchange.getResponseHeaders().add("Location", "http://169.254.169.254/");
            exchange.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
            exchange.getResponseHeaders().add("Set-Cookie", "a=1");
            exchange.getResponseHeaders().add("Set-Cookie", "b=2");
            respond(exchange, 302, "moved");
        };
        HttpResponse<String> response = send(request("/users"));
        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(response.headers().allValues("Set-Cookie")).containsExactly("a=1", "b=2");
        assertThat(response.headers().firstValue("Access-Control-Allow-Origin")).isEmpty();

        reply = exchange -> respond(exchange, 404, "{\"error\":\"nope\"}");
        response = send(request("/users"));
        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).isEqualTo("{\"error\":\"nope\"}");
    }

    @Test
    void relaysChunkedHeadAndEmptyResponses() throws Exception {
        String large = "x".repeat(3_000_000);
        reply = exchange -> respondChunked(exchange, large);
        assertThat(send(request("/users")).body()).isEqualTo(large);

        reply = exchange -> {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        };
        assertThat(send(request("/users")).statusCode()).isEqualTo(204);
        assertThat(send(request("/users").method("HEAD", BodyPublishers.noBody())).statusCode()).isEqualTo(204);
    }

    @Test
    void aTruncatedDownstreamResponseIsNotPresentedAsComplete() {
        reply = exchange -> {
            exchange.sendResponseHeaders(200, 0);
            exchange.getResponseBody().write(new byte[50_000]);
            exchange.getResponseBody().flush();
            sleep(2_000);
            exchange.close();
        };
        assertThatThrownBy(() -> send(request("/users"))).isInstanceOf(IOException.class);
    }

    @Test
    void rejectsOversizedBodiesWithAndWithoutContentLength() throws Exception {
        byte[] body = new byte[1024 * 1024 + 1];
        assertThat(send(request("/users").POST(BodyPublishers.ofByteArray(body))).statusCode()).isEqualTo(413);
        assertThat(send(request("/users").POST(BodyPublishers.ofInputStream(
                () -> new java.io.ByteArrayInputStream(body)))).statusCode()).isEqualTo(413);
        assertThat(received.get()).isNull();
    }

    @Test
    void mapsTimeoutsAndConnectionFailures() throws Exception {
        reply = exchange -> {
            sleep(2_000);
            exchange.close();
        };
        assertThat(send(request("/users")).statusCode()).isEqualTo(504);

        routeUsersTo("http://127.0.0.1:" + unusedPort());
        HttpResponse<String> response = send(request("/users"));
        assertThat(response.statusCode()).isEqualTo(502);
        assertThat(response.body()).contains("could not be reached").doesNotContain("127.0.0.1");
    }

    @Test
    void failsFastOnceTheCircuitOpens() throws Exception {
        reply = exchange -> respond(exchange, 503, "down");
        for (int i = 0; i < 10; i++) {
            assertThat(send(request("/users")).body()).isEqualTo("down");
        }
        received.set(null);

        assertThat(send(request("/users")).statusCode()).isEqualTo(503);
        assertThat(received.get()).isNull();
        // Other routes are unaffected
        assertThat(circuitBreakers.circuitBreaker("order-service").getState()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void reportsDisabledAndUnknownRoutes() throws Exception {
        jdbc.update("UPDATE gateway_routes SET enabled = FALSE");
        refreshRoutes();
        assertThat(send(request("/users")).statusCode()).isEqualTo(503);
        assertThat(send(request("/unknown")).statusCode()).isEqualTo(404);
    }

    private void routeUsersTo(String uri) {
        jdbc.update("UPDATE gateway_routes SET uri = ? WHERE route_id = 'user-service'", uri);
        refreshRoutes();
    }

    private void refreshRoutes() {
        transaction.executeWithoutResult(status -> events.publishEvent(new RoutesChangedEvent()));
    }

    private URI url(String path) {
        return URI.create("http://127.0.0.1:" + port + "/api/v1/proxy" + path);
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(url(path)).header("Authorization", bearer(user));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
        return client.send(request.build(), BodyHandlers.ofString());
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private static void respondChunked(HttpExchange exchange, String body) throws IOException {
        exchange.sendResponseHeaders(200, 0);
        exchange.getResponseBody().write(body.getBytes(StandardCharsets.UTF_8));
        exchange.close();
    }

    private static int unusedPort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
