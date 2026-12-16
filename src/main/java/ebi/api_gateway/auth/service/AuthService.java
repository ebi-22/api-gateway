package ebi.api_gateway.auth.service;

import ebi.api_gateway.auth.dto.request.LoginRequest;
import ebi.api_gateway.auth.dto.request.RefreshTokenRequest;
import ebi.api_gateway.auth.dto.request.RegisterRequest;
import ebi.api_gateway.auth.dto.response.AuthResponse;
import ebi.api_gateway.auth.entity.RefreshToken;
import ebi.api_gateway.auth.repository.RefreshTokenRepository;
import ebi.api_gateway.exception.ConflictException;
import ebi.api_gateway.exception.ResourceNotFoundException;
import ebi.api_gateway.exception.UnauthorizedException;
import ebi.api_gateway.security.JwtProperties;
import ebi.api_gateway.security.JwtService;
import ebi.api_gateway.security.RefreshTokenCodec;
import ebi.api_gateway.user.entity.Role;
import ebi.api_gateway.user.entity.User;
import ebi.api_gateway.user.repository.RoleRepository;
import ebi.api_gateway.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Handles user registration, login, token refresh, and logout.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private static final String DEFAULT_ROLE = "ROLE_USER";

    /** A retry this soon after rotation is a client race, not evidence of theft. */
    private static final Duration ROTATION_GRACE = Duration.ofSeconds(10);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtService jwtService;
    private final JwtProperties jwtProperties;
    private final RefreshTokenCodec refreshTokenCodec;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = User.normalizeEmail(request.getEmail());
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("An account with this email already exists");
        }

        Role defaultRole = roleRepository.findByName(DEFAULT_ROLE)
                .orElseThrow(() -> new IllegalStateException("Default role " + DEFAULT_ROLE + " is missing"));

        User user = userRepository.save(User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .firstName(request.getFirstName().trim())
                .lastName(request.getLastName().trim())
                .roles(new HashSet<>(Set.of(defaultRole)))
                .build());
        log.info("New user registered: {}", user.getId());
        return issueTokens(user);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        // Verifies the password first and only then the account state (see SecurityConfig)
        Authentication authentication = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(
                        User.normalizeEmail(request.getEmail()), request.getPassword()));
        User user = (User) authentication.getPrincipal();

        refreshTokenRepository.revokeAllUserTokens(user);
        log.info("User logged in: {}", user.getId());
        return issueTokens(user);
    }

    /**
     * Exchanges a refresh token for a new token pair. Rejections must still commit:
     * detecting reuse revokes the user's remaining tokens.
     */
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public AuthResponse refresh(RefreshTokenRequest request) {
        RefreshToken stored = refreshTokenRepository
                .findByTokenHashForUpdate(refreshTokenCodec.hash(request.getRefreshToken()))
                .orElseThrow(AuthService::invalidRefreshToken);
        User user = stored.getUser();

        if (stored.isRevoked()) {
            revokeSessionsIfStolen(stored);
            throw invalidRefreshToken();
        }
        if (stored.isExpired() || !user.isEnabled() || !user.isAccountNonLocked()) {
            throw invalidRefreshToken();
        }

        stored.rotate();
        log.info("Token refreshed for user: {}", user.getId());
        return issueTokens(user);
    }

    @Transactional
    public void logout(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));
        refreshTokenRepository.revokeAllUserTokens(user);
        log.info("User logged out: {}", userId);
    }

    /**
     * A rotated token was already exchanged, so someone presenting it again holds a copy.
     * Either party could be the attacker, hence every session is ended.
     */
    private void revokeSessionsIfStolen(RefreshToken token) {
        boolean withinGrace = token.getRevokedAt().plus(ROTATION_GRACE).isAfter(OffsetDateTime.now());
        if (token.isRotated() && !withinGrace) {
            log.warn("Refresh token reuse detected for user {}; revoking all sessions", token.getUser().getId());
            refreshTokenRepository.revokeAllUserTokens(token.getUser());
        }
    }

    private static UnauthorizedException invalidRefreshToken() {
        return new UnauthorizedException("Refresh token is invalid or expired");
    }

    private AuthResponse issueTokens(User user) {
        String refreshToken = refreshTokenCodec.generate();
        refreshTokenRepository.save(RefreshToken.builder()
                .tokenHash(refreshTokenCodec.hash(refreshToken))
                .user(user)
                .expiresAt(OffsetDateTime.now().plus(Duration.ofMillis(jwtProperties.getRefreshTokenExpiration())))
                .build());

        return AuthResponse.builder()
                .accessToken(jwtService.generateAccessToken(user))
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .expiresIn(jwtProperties.getAccessTokenExpiration() / 1000)
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .roles(user.getRoles().stream().map(Role::getName).collect(Collectors.toSet()))
                .build();
    }
}
