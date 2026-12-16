package ebi.api_gateway.exception;

import ebi.api_gateway.support.PostgresIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.net.URI;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Client mistakes must yield a 4xx in the standard envelope, never a 500. */
class ApiErrorTest extends PostgresIntegrationTest {

    private String admin;

    @BeforeEach
    void logIn() {
        admin = bearer(createUser("root@example.com", "ROLE_ADMIN"));
    }

    @ParameterizedTest
    @CsvSource({
            "GET,    /api/v1/users?page=-1,                   400",
            "GET,    /api/v1/users?size=0,                    400",
            "GET,    /api/v1/users?size=1000000,              400",
            "GET,    /api/v1/users?sortBy=passwordHash,       400",
            "GET,    /api/v1/users?sortDir=sideways,          400",
            "GET,    /api/v1/users?page=abc,                  400",
            "GET,    /api/v1/audit-logs?size=1000000,         400",
            "GET,    /api/v1/audit-logs?from=yesterday,       400",
            "PATCH,  /api/v1/users/1/enable,                  400",
            "GET,    /api/v1/users/99999,                     404",
            "GET,    /api/v1/nothing-here,                    404",
            "DELETE, /api/v1/users,                           405",
            "POST,   /api/v1/routes,                          415",
    })
    void mapsClientErrors(String method, String url, int expectedStatus) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(method), URI.create(url)).header("Authorization", admin)
                        .content("x"))
                .andExpect(status().is(expectedStatus))
                .andExpect(jsonPath("$.status").value("error"))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    void namesTheInvalidParameter() throws Exception {
        mvc.perform(get("/api/v1/users?page=-1").header("Authorization", admin))
                .andExpect(jsonPath("$.errors.page").isNotEmpty());
    }

    @Test
    void explainsWhatWasWrong() throws Exception {
        mvc.perform(request(HttpMethod.PATCH, "/api/v1/users/1/enable").header("Authorization", admin))
                .andExpect(jsonPath("$.message").value("Required parameter 'enabled' is not present."));
        mvc.perform(get("/api/v1/nothing-here").header("Authorization", admin))
                .andExpect(jsonPath("$.message").value("Resource not found"));
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(jsonPath("$.message").value("Failed to read request"));
    }

    @Test
    void acceptsDocumentedSorting() throws Exception {
        mvc.perform(get("/api/v1/users?sortBy=email&sortDir=ASC").header("Authorization", admin))
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{", "", "[]", "{\"email\":{}}"})
    void rejectsMalformedJson(String body) throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("error"));
    }

    @Test
    void validatesRegistration() throws Exception {
        register("a@b", "Ada", "password1").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").isNotEmpty());
        register("a@example.com", " A ", "password1").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.firstName").isNotEmpty());
        register("a@example.com", "Ada", "é".repeat(40)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.passwordWithinHashLimit").isNotEmpty());
        register("  a@example.com ", " Ada ", "password1").andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.firstName").value("Ada"));
    }

    private ResultActions register(String email, String firstName, String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s","firstName":"%s","lastName":"Lovelace","password":"%s"}"""
                .formatted(email, firstName, password)));
    }
}
