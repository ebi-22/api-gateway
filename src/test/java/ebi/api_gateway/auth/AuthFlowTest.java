package ebi.api_gateway.auth;

import com.jayway.jsonpath.JsonPath;
import ebi.api_gateway.support.PostgresIntegrationTest;
import ebi.api_gateway.user.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthFlowTest extends PostgresIntegrationTest {

    private static final String EMAIL = "ada@example.com";

    @Test
    void registersThenAuthenticatesWithTheIssuedToken() throws Exception {
        String body = register("Ada@Example.com").andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.email").value(EMAIL))
                .andExpect(jsonPath("$.data.roles[0]").value("ROLE_USER"))
                .andReturn().getResponse().getContentAsString();

        mvc.perform(get("/api/v1/users/1").header("Authorization", "Bearer " + read(body, "accessToken")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value(EMAIL));
    }

    @Test
    void rejectsDuplicateEmailRegardlessOfCase() throws Exception {
        createUser(EMAIL, "ROLE_USER");
        register("ADA@example.com").andExpect(status().isConflict());
    }

    @Test
    void allowsTwoLoginsInTheSameSecond() throws Exception {
        createUser(EMAIL, "ROLE_USER");
        login(EMAIL, PASSWORD).andExpect(status().isOk());
        login(EMAIL, PASSWORD).andExpect(status().isOk());
    }

    @Test
    void storesOnlyADigestOfTheRefreshToken() throws Exception {
        String token = loginForRefreshToken();
        assertThat(jdbc.queryForObject("SELECT token_hash FROM refresh_tokens", String.class))
                .hasSize(64).isNotEqualTo(token);
    }

    @Test
    void rotatesRefreshTokens() throws Exception {
        String first = loginForRefreshToken();
        String second = read(refresh(first).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "refreshToken");

        refresh(first).andExpect(status().isUnauthorized());
        refresh(second).andExpect(status().isOk());
    }

    @Test
    void reusingARotatedTokenEndsAllSessions() throws Exception {
        String stolen = loginForRefreshToken();
        String current = read(refresh(stolen).andReturn().getResponse().getContentAsString(), "refreshToken");
        jdbc.update("UPDATE refresh_tokens SET revoked_at = revoked_at - INTERVAL '1 minute' WHERE rotated");

        refresh(stolen).andExpect(status().isUnauthorized());
        refresh(current).andExpect(status().isUnauthorized());
    }

    @Test
    void aTokenEndedByANewerLoginDoesNotEndTheNewerSession() throws Exception {
        String old = loginForRefreshToken();
        String current = read(login(EMAIL, PASSWORD).andReturn().getResponse().getContentAsString(), "refreshToken");
        jdbc.update("UPDATE refresh_tokens SET revoked_at = revoked_at - INTERVAL '1 minute' WHERE revoked");

        refresh(old).andExpect(status().isUnauthorized());
        refresh(current).andExpect(status().isOk());
    }

    @Test
    void concurrentRefreshesRedeemATokenOnlyOnce() throws Exception {
        String token = loginForRefreshToken();
        Callable<Integer> attempt = () -> refresh(token).andReturn().getResponse().getStatus();

        try (var executor = Executors.newFixedThreadPool(4)) {
            var results = executor.invokeAll(Stream.generate(() -> attempt).limit(4).toList());
            int succeeded = 0;
            for (var result : results) {
                succeeded += result.get() == 200 ? 1 : 0;
            }
            assertThat(succeeded).isEqualTo(1);
        }
    }

    @Test
    void disablingLockingOrDemotingAUserAppliesToExistingAccessTokens() throws Exception {
        User admin = createUser(EMAIL, "ROLE_ADMIN");
        String token = bearer(admin);
        listUsers(token).andExpect(status().isOk());

        jdbc.update("UPDATE users SET account_locked = TRUE");
        listUsers(token).andExpect(status().isUnauthorized());

        jdbc.update("UPDATE users SET account_locked = FALSE, enabled = FALSE");
        listUsers(token).andExpect(status().isUnauthorized());

        jdbc.update("UPDATE users SET enabled = TRUE");
        jdbc.update("DELETE FROM user_roles");
        listUsers(token).andExpect(status().isForbidden());
    }

    @Test
    void aDeletedUsersTokenDoesNotWorkForANewAccountWithTheSameEmail() throws Exception {
        User deleted = createUser(EMAIL, "ROLE_USER");
        String oldToken = bearer(deleted);
        jdbc.update("UPDATE users SET deleted_at = now(), enabled = FALSE");
        register(EMAIL).andExpect(status().isCreated());

        mvc.perform(get("/api/v1/users/2").header("Authorization", oldToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void revealsAccountStateOnlyToSomeoneWhoKnowsThePassword() throws Exception {
        createUser(EMAIL, "ROLE_USER");
        jdbc.update("UPDATE users SET enabled = FALSE");

        login(EMAIL, "wrong-password").andExpect(jsonPath("$.message").value("Invalid email or password"));
        login(EMAIL, PASSWORD).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Account is disabled"));
    }

    @Test
    void logoutRequiresAuthenticationAndRevokesRefreshTokens() throws Exception {
        mvc.perform(post("/api/v1/auth/logout")).andExpect(status().isUnauthorized());

        String body = loginBody();
        mvc.perform(post("/api/v1/auth/logout").header("Authorization", "Bearer " + read(body, "accessToken")))
                .andExpect(status().isOk());
        refresh(read(body, "refreshToken")).andExpect(status().isUnauthorized());
    }

    private String loginBody() throws Exception {
        createUser(EMAIL, "ROLE_USER");
        return login(EMAIL, PASSWORD).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private String loginForRefreshToken() throws Exception {
        return read(loginBody(), "refreshToken");
    }

    private ResultActions listUsers(String authorization) throws Exception {
        return mvc.perform(get("/api/v1/users").header("Authorization", authorization));
    }

    private ResultActions register(String email) throws Exception {
        return postJson("/api/v1/auth/register", Map.of("email", email, "password", PASSWORD,
                "firstName", "Ada", "lastName", "Lovelace"));
    }

    private ResultActions login(String email, String password) throws Exception {
        return postJson("/api/v1/auth/login", Map.of("email", email, "password", password));
    }

    private ResultActions refresh(String token) throws Exception {
        return postJson("/api/v1/auth/refresh", Map.of("refreshToken", token));
    }

    private ResultActions postJson(String url, Map<String, String> body) throws Exception {
        return mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON)
                .content(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(body)));
    }

    private static String read(String body, String field) {
        return JsonPath.read(body, "$.data." + field);
    }
}
