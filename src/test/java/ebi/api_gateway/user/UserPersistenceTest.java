package ebi.api_gateway.user;

import ebi.api_gateway.support.PostgresIntegrationTest;
import ebi.api_gateway.user.dto.response.UserResponse;
import ebi.api_gateway.user.entity.User;
import ebi.api_gateway.user.repository.UserRepository;
import ebi.api_gateway.user.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;

import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class UserPersistenceTest extends PostgresIntegrationTest {

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private UserService userService;

    @Test
    void populatesAuditColumnsOnSave() {
        User saved = save("audit@example.com", "Ada", null);

        assertThat(saved.getCreatedDateTime()).isNotNull();
        assertThat(saved.getUpdatedDateTime()).isNotNull();
        assertThat(saved.getCreatedBy()).isEqualTo("system");
    }

    @Test
    void listsActiveUsersWithoutSearchTerm() {
        save("active@example.com", "Ada", null);
        save("deleted@example.com", "Bob", OffsetDateTime.now());

        assertThat(search(null)).containsExactly("active@example.com");
    }

    @Test
    void searchIsCaseInsensitiveAndTreatsWildcardsLiterally() {
        save("ada_1@example.com", "Ada", null);
        save("bob@example.com", "Bob", null);

        assertThat(search("ADA")).containsExactly("ada_1@example.com");
        assertThat(search("_")).containsExactly("ada_1@example.com");
        assertThat(search("%")).isEmpty();
    }

    private java.util.List<String> search(String term) {
        return userService.getUsers(term, PageRequest.of(0, 10)).map(UserResponse::getEmail).getContent();
    }

    private User save(String email, String firstName, OffsetDateTime deletedAt) {
        return userRepository.save(User.builder()
                .email(email).passwordHash("hash").firstName(firstName).lastName("Tester")
                .deletedAt(deletedAt).build());
    }
}
