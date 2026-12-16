package ebi.api_gateway.user;

import ebi.api_gateway.support.PostgresIntegrationTest;
import ebi.api_gateway.user.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LastAdminTest extends PostgresIntegrationTest {

    @Test
    void theLastAdminCannotBeDemotedDisabledOrDeleted() throws Exception {
        User admin = createUser("root@example.com", "ROLE_ADMIN");
        String url = "/api/v1/users/" + admin.getId();
        List<MockHttpServletRequestBuilder> requests = List.of(
                delete(url), delete(url + "/roles/ROLE_ADMIN"), patch(url + "/enable").param("enabled", "false"));

        for (var request : requests) {
            mvc.perform(request.header("Authorization", bearer(admin))).andExpect(status().isConflict());
        }
    }

    @Test
    void anAdminCanBeDeletedWhileAnotherRemains() throws Exception {
        User admin = createUser("root@example.com", "ROLE_ADMIN");
        User other = createUser("other@example.com", "ROLE_ADMIN");

        mvc.perform(delete("/api/v1/users/" + other.getId()).header("Authorization", bearer(admin)))
                .andExpect(status().isOk());
    }
}
