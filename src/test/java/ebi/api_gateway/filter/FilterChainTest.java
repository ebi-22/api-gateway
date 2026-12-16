package ebi.api_gateway.filter;

import ebi.api_gateway.config.RateLimitProperties;
import ebi.api_gateway.support.PostgresIntegrationTest;
import ebi.api_gateway.user.entity.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.net.URI;
import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class FilterChainTest extends PostgresIntegrationTest {

    @Autowired
    private RateLimitProperties rateLimit;

    @AfterEach
    void disableRateLimiting() {
        rateLimit.setEnabled(false);
    }

    @Test
    void answersCorsPreflightOnlyForAllowedOrigins() throws Exception {
        preflight("http://localhost:3000").andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));
        preflight("https://evil.example").andExpect(status().isForbidden());
    }

    @Test
    void auditsRejectedRequestsWithTheRealClientIp() throws Exception {
        String uri = "/api/v1/users/" + "x".repeat(2000);
        mvc.perform(get(uri).with(from("203.0.113.1")).header("X-Forwarded-For", "y".repeat(500)))
                .andExpect(status().isUnauthorized());

        Map<String, Object> entry = awaitAuditEntry();
        assertThat(entry.get("status_code")).isEqualTo(401);
        assertThat(entry.get("client_ip")).isEqualTo("203.0.113.1");
        assertThat((String) entry.get("uri")).hasSize(1000);
    }

    @Test
    void auditsTheAuthenticatedUser() throws Exception {
        User user = createUser("ada@example.com", "ROLE_USER");
        mvc.perform(get("/api/v1/users").header("Authorization", bearer(user))).andExpect(status().isForbidden());

        assertThat(awaitAuditEntry().get("user_email")).isEqualTo("ada@example.com");
    }

    @Test
    void doesNotAuditHealthProbes() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/users")).andExpect(status().isUnauthorized());

        assertThat(awaitAuditEntry().get("uri")).isEqualTo("/api/v1/users");
    }

    @Test
    void limitsUnauthenticatedRequestsBeforeAuthorization() throws Exception {
        rateLimit.setEnabled(true);
        RequestPostProcessor client = from("203.0.113.2");
        int attempts = 0;
        // The bucket refills while the test runs, so allow a few extra requests
        while (mvc.perform(get("/api/v1/users").with(client)).andReturn().getResponse().getStatus() == 401) {
            assertThat(++attempts).isLessThan(2 * rateLimit.getDefaultRequestsPerMinute());
        }
        assertThat(attempts).isGreaterThanOrEqualTo(rateLimit.getDefaultRequestsPerMinute());
        // General traffic does not consume the login budget
        login("/api/v1/auth/login", client).andExpect(status().isUnauthorized());
    }

    @Test
    void encodingThePathDoesNotEscapeTheLoginLimit() throws Exception {
        rateLimit.setEnabled(true);
        RequestPostProcessor client = from("203.0.113.3");
        login("/api/v1/%61uth/login", client).andExpect(header().string("X-Rate-Limit-Limit",
                String.valueOf(rateLimit.getAuthRequestsPerMinute())));
    }

    private ResultActions login(String rawPath, RequestPostProcessor client) throws Exception {
        return mvc.perform(post(URI.create(rawPath)).with(client).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"nobody@example.com\",\"password\":\"x\"}"));
    }

    private ResultActions preflight(String origin) throws Exception {
        return mvc.perform(options("/api/v1/users").header("Origin", origin)
                .header("Access-Control-Request-Method", "GET")
                .header("Access-Control-Request-Headers", "Authorization"));
    }

    private Map<String, Object> awaitAuditEntry() {
        await().atMost(Duration.ofSeconds(5))
                .until(() -> jdbc.queryForObject("SELECT count(*) FROM audit_logs", Long.class) == 1);
        return jdbc.queryForMap("SELECT * FROM audit_logs");
    }

    private static RequestPostProcessor from(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }
}
