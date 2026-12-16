package ebi.api_gateway.config;

import ebi.api_gateway.user.entity.Role;
import ebi.api_gateway.user.entity.User;
import ebi.api_gateway.user.repository.RoleRepository;
import ebi.api_gateway.user.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Set;

/**
 * Creates the first administrator from environment variables. Without it a fresh
 * installation has no admin and no API through which to create one.
 * Does nothing once any active administrator exists.
 */
@Slf4j
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final int MIN_PASSWORD_LENGTH = 12;

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String password;

    public AdminBootstrap(UserRepository userRepository, RoleRepository roleRepository,
                          PasswordEncoder passwordEncoder,
                          @Value("${bootstrap.admin.email:}") String email,
                          @Value("${bootstrap.admin.password:}") String password) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.email = User.normalizeEmail(email);
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (email.isBlank() || userRepository.countActiveWithRole(Role.ADMIN) > 0) {
            return;
        }
        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException(
                    "Bootstrap admin password must have at least " + MIN_PASSWORD_LENGTH + " characters");
        }
        if (userRepository.existsByEmail(email)) {
            // Promoting would hand admin rights to whoever registered this address first
            log.error("Admin bootstrap skipped: the configured email already belongs to a regular account");
            return;
        }
        Role admin = roleRepository.findByName(Role.ADMIN)
                .orElseThrow(() -> new IllegalStateException(Role.ADMIN + " is missing"));
        User saved = userRepository.save(User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(password))
                .firstName("System")
                .lastName("Administrator")
                .roles(new HashSet<>(Set.of(admin)))
                .build());
        log.info("Bootstrap administrator created: user {}", saved.getId());
    }
}
