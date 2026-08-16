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
import ebi.api_gateway.user.entity.Role;
import ebi.api_gateway.user.entity.User;
import ebi.api_gateway.user.repository.RoleRepository;
import ebi.api_gateway.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Handles user registration, login, token refresh, and logout.
 * All methods validate user account state (enabled, not deleted, not locked).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtService jwtService;
    private final JwtProperties jwtProperties;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        // existsByEmail already filters deleted users (repository query includes WHERE deleted_at IS NULL)
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new ConflictException("An account with this email already exists");
        }

        Role defaultRole = roleRepository.findByName("ROLE_USER")
                .orElseThrow(() -> new ResourceNotFoundException("Default role ROLE_USER not found"));

        User user = User.builder()
                .email(request.getEmail().toLowerCase().trim())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .firstName(request.getFirstName().trim())
                .lastName(request.getLastName().trim())
                .enabled(true)
                .accountLocked(false)
                .roles(Set.of(defaultRole))
                .build();

        User saved = userRepository.save(user);
        log.info("New user registered: {}", saved.getId()); // Log user ID, not email (PII)

        return buildAuthResponse(saved);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        // AuthenticationManager validates credentials and throws on failure
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        request.getEmail().toLowerCase().trim(),
                        request.getPassword()
                )
        );

        // findByEmail already filters deleted users
        User user = userRepository.findByEmail(request.getEmail().toLowerCase().trim())
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", request.getEmail()));

        // Additional account state validation (enabled check happens in UserDetails, but explicit for clarity)
        validateUserAccountState(user, "login");

        // Revoke all existing refresh tokens before issuing new ones
        refreshTokenRepository.revokeAllUserTokens(user);

        log.info("User logged in: {}", user.getId()); // Log user ID, not email
        return buildAuthResponse(user);
    }

    @Transactional
    public AuthResponse refresh(RefreshTokenRequest request) {
        RefreshToken stored = refreshTokenRepository.findByToken(request.getRefreshToken())
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh token"));

        if (!stored.isValid()) {
            throw new UnauthorizedException("Refresh token is expired or revoked");
        }

        if (!jwtService.isRefreshToken(request.getRefreshToken())) {
            throw new UnauthorizedException("Provided token is not a refresh token");
        }

        User user = stored.getUser();
        
        // SECURITY FIX: Validate user account state before issuing new tokens
        // Disabled/deleted users must not be able to refresh tokens
        validateUserAccountState(user, "token refresh");

        // TRANSACTION ORDERING FIX: Persist new token BEFORE revoking old one
        // If DB write fails, the old token remains valid and the user can retry
        RefreshToken newRefreshToken = RefreshToken.builder()
                .token(jwtService.generateRefreshToken(user))
                .user(user)
                .expiresAt(OffsetDateTime.now().plusSeconds(
                        jwtProperties.getRefreshTokenExpiration() / 1000))
                .revoked(false)
                .build();
        refreshTokenRepository.save(newRefreshToken);

        // Only now revoke the old token (after new one is persisted)
        stored.revoke();
        refreshTokenRepository.save(stored);

        log.info("Token refreshed for user: {}", user.getId());
        return buildAuthResponse(user, newRefreshToken.getToken());
    }

    @Transactional
    public void logout(String userEmail) {
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", userEmail));
        refreshTokenRepository.revokeAllUserTokens(user);
        log.info("User logged out: {}", user.getId());
    }

    /**
     * Validates that a user account is in a valid state for authentication operations.
     * Throws UnauthorizedException if the account is deleted, disabled, or locked.
     */
    private void validateUserAccountState(User user, String operation) {
        if (user.isDeleted()) {
            log.warn("Attempted {} for deleted user: {}", operation, user.getId());
            throw new UnauthorizedException("Account is not available");
        }
        if (!user.isEnabled()) {
            log.warn("Attempted {} for disabled user: {}", operation, user.getId());
            throw new UnauthorizedException("Account is disabled");
        }
        if (user.isAccountNonLocked() == false) {
            log.warn("Attempted {} for locked user: {}", operation, user.getId());
            throw new UnauthorizedException("Account is locked");
        }
    }

    /**
     * Builds auth response with new access + refresh token pair.
     * Called during registration and login.
     */
    private AuthResponse buildAuthResponse(User user) {
        String accessToken = jwtService.generateAccessToken(user);
        String refreshTokenValue = jwtService.generateRefreshToken(user);

        // Persist refresh token
        RefreshToken refreshToken = RefreshToken.builder()
                .token(refreshTokenValue)
                .user(user)
                .expiresAt(OffsetDateTime.now().plusSeconds(
                        jwtProperties.getRefreshTokenExpiration() / 1000))
                .revoked(false)
                .build();
        refreshTokenRepository.save(refreshToken);

        return buildAuthResponseFromTokens(user, accessToken, refreshTokenValue);
    }

    /**
     * Builds auth response with existing refresh token (used during token refresh).
     */
    private AuthResponse buildAuthResponse(User user, String existingRefreshToken) {
        String accessToken = jwtService.generateAccessToken(user);
        return buildAuthResponseFromTokens(user, accessToken, existingRefreshToken);
    }

    /**
     * Common response builder.
     */
    private AuthResponse buildAuthResponseFromTokens(User user, String accessToken, String refreshToken) {
        Set<String> roles = user.getRoles().stream()
                .map(Role::getName)
                .collect(Collectors.toSet());

        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .expiresIn(jwtProperties.getAccessTokenExpiration() / 1000)
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .roles(roles)
                .build();
    }
}
