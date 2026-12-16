package ebi.api_gateway.support;

import ebi.api_gateway.config.AsyncConfig;
import ebi.api_gateway.security.JwtService;
import ebi.api_gateway.user.entity.Role;
import ebi.api_gateway.user.entity.User;
import ebi.api_gateway.user.repository.RoleRepository;
import ebi.api_gateway.user.repository.UserRepository;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import static org.awaitility.Awaitility.await;

/**
 * Boots the full application against a real PostgreSQL instance with the real Flyway
 * migrations and {@code ddl-auto=validate}, exactly as production does.
 */
@SpringBootTest
@AutoConfigureMockMvc
public abstract class PostgresIntegrationTest {

    /** One server for the whole JVM; Spring caches the context across test classes. */
    private static final EmbeddedPostgres POSTGRES = startPostgres();

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected MockMvc mvc;
    @Autowired
    @Qualifier(AsyncConfig.AUDIT_EXECUTOR)
    private ThreadPoolTaskExecutor auditExecutor;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private JwtService jwtService;

    protected static final String PASSWORD = "correct-horse-battery";
    /** Low BCrypt cost keeps tests fast; the encoder reads the cost from the hash. */
    private static final String PASSWORD_HASH = new BCryptPasswordEncoder(4).encode(PASSWORD);

    protected User createUser(String email, String... roleNames) {
        Set<Role> roles = Arrays.stream(roleNames)
                .map(name -> roleRepository.findByName(name).orElseThrow())
                .collect(Collectors.toSet());
        return userRepository.save(User.builder().email(email).passwordHash(PASSWORD_HASH)
                .firstName("Test").lastName("User").roles(roles).build());
    }

    protected String bearer(User user) {
        return "Bearer " + jwtService.generateAccessToken(user);
    }

    private static EmbeddedPostgres startPostgres() {
        try {
            return EmbeddedPostgres.start();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not start embedded PostgreSQL", e);
        }
    }

    @DynamicPropertySource
    static void applicationProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> POSTGRES.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
        registry.add("jwt.secret", () -> "integration-test-signing-key-that-is-long-enough-0123456789");
        // Tests share one client IP; rate limiting has its own tests
        registry.add("rate-limiting.enabled", () -> "false");
    }

    @BeforeEach
    void cleanDatabase() {
        // Let audit writes of the previous test finish first
        await().until(() -> auditExecutor.getActiveCount() == 0 && auditExecutor.getQueueSize() == 0);
        jdbc.execute("TRUNCATE refresh_tokens, user_roles, users, audit_logs RESTART IDENTITY CASCADE");
    }
}
