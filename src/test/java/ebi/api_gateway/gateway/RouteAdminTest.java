package ebi.api_gateway.gateway;

import com.jayway.jsonpath.JsonPath;
import ebi.api_gateway.support.PostgresIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RouteAdminTest extends PostgresIntegrationTest {

    private String authorization;

    @BeforeEach
    void logIn() {
        authorization = bearer(createUser("root@example.com", "ROLE_ADMIN"));
    }

    @AfterEach
    void removeRoutes() {
        jdbc.update("DELETE FROM gateway_routes WHERE route_id = 'payments'");
    }

    @Test
    void createsAndUpdatesARoute() throws Exception {
        String body = create("payments", "http://payments:8080/", "/api/v1/proxy/payments/**")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.uri").value("http://payments:8080"))
                .andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(body, "$.data.id");

        send(put("/api/v1/routes/" + id), json(null, "https://pay.internal", "/api/v1/proxy/payments/**"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.uri").value("https://pay.internal"))
                .andExpect(jsonPath("$.data.routeId").value("payments"));
    }

    @Test
    void rejectsDuplicateIdsAndPatterns() throws Exception {
        create("user-service", "http://x", "/api/v1/proxy/new/**").andExpect(status().isConflict());
        create("payments", "http://x", "/api/v1/proxy/users/**").andExpect(status().isConflict());
    }

    @ParameterizedTest
    @CsvSource({
            "Bad_ID,   http://x,                /api/v1/proxy/p/**",
            "payments, ftp://x,                 /api/v1/proxy/p/**",
            "payments, file:///etc/passwd,      /api/v1/proxy/p/**",
            "payments, payments:8080,           /api/v1/proxy/p/**",
            "payments, http://user:pw@x,        /api/v1/proxy/p/**",
            "payments, http://x?a=b,            /api/v1/proxy/p/**",
            "payments, http://x,                /api/v1/users/**",
            "payments, http://x,                /api/v1/proxy/{p",
    })
    void rejectsInvalidRoutes(String routeId, String uri, String pattern) throws Exception {
        create(routeId, uri, pattern).andExpect(status().isBadRequest());
    }

    @Test
    void isRestrictedToAdmins() throws Exception {
        mvc.perform(get("/api/v1/routes").header("Authorization", bearer(createUser("a@example.com", "ROLE_USER"))))
                .andExpect(status().isForbidden());
    }

    private ResultActions create(String routeId, String uri, String pattern) throws Exception {
        return send(post("/api/v1/routes"), json(routeId, uri, pattern));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String json) throws Exception {
        return mvc.perform(request.header("Authorization", authorization)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static String json(String routeId, String uri, String pattern) {
        String id = routeId == null ? "" : "\"routeId\":\"" + routeId + "\",";
        return "{" + id + "\"serviceName\":\"Payments\",\"uri\":\"" + uri
                + "\",\"pathPattern\":\"" + pattern + "\",\"stripPrefix\":3}";
    }
}
