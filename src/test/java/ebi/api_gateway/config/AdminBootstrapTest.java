package ebi.api_gateway.config;

import ebi.api_gateway.support.PostgresIntegrationTest;
import ebi.api_gateway.user.entity.Role;
import ebi.api_gateway.user.repository.RoleRepository;
import ebi.api_gateway.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AdminBootstrapTest extends PostgresIntegrationTest {

    @Autowired
    private UserRepository users;
    @Autowired
    private RoleRepository roles;
    @Autowired
    private PasswordEncoder encoder;

    @Test
    void createsTheFirstAdminOnce() {
        bootstrap("Root@Example.com", "a-long-password");
        bootstrap("second@example.com", "a-long-password");

        assertThat(users.countActiveWithRole(Role.ADMIN)).isEqualTo(1);
        assertThat(users.findByEmail("root@example.com")).isPresent();
    }

    @Test
    void doesNothingWhenUnconfigured() {
        bootstrap("", "");
        assertThat(users.count()).isZero();
    }

    @Test
    void rejectsShortPasswordsAndNeverPromotesExistingAccounts() {
        assertThatThrownBy(() -> bootstrap("root@example.com", "short")).isInstanceOf(IllegalStateException.class);

        createUser("root@example.com", "ROLE_USER");
        bootstrap("root@example.com", "a-long-password");
        assertThat(users.countActiveWithRole(Role.ADMIN)).isZero();
    }

    private void bootstrap(String email, String password) {
        new AdminBootstrap(users, roles, encoder, email, password).run(null);
    }
}
