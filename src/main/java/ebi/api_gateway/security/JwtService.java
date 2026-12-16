package ebi.api_gateway.security;

import ebi.api_gateway.user.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Issues and verifies JWT access tokens.
 * The subject is the user ID rather than the email: emails can be re-registered after an
 * account is deleted, and must not let an old token act as the new account.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class JwtService {

    private static final int MIN_SECRET_BYTES = 32;
    private static final String TYPE_CLAIM = "type";
    private static final String ACCESS_TYPE = "access";

    /** Values published in this repository's history; anyone could sign tokens with them. */
    private static final Set<String> PUBLISHED_SECRETS = Set.of(
            "ThisIsAVeryLongSecretKeyForJWTSigningThatIsAtLeast256BitsLong!!!!",
            "ThisMustBeAtLeast32CharactersLongForHMACSHA256Security!!",
            "YourProductionSecretKeyMustBeAtLeast32Characters!!");

    private final JwtProperties jwtProperties;
    private SecretKey signingKey;

    @PostConstruct
    void init() {
        String secret = jwtProperties.getSecret();
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("JWT secret is not configured. Set the JWT_SECRET environment variable.");
        }
        if (PUBLISHED_SECRETS.contains(secret)) {
            throw new IllegalStateException("JWT_SECRET is a publicly known example value. Generate a new one.");
        }
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("JWT secret is too weak: at least " + MIN_SECRET_BYTES + " bytes are required.");
        }
        signingKey = Keys.hmacShaKeyFor(keyBytes);
    }

    public String generateAccessToken(User user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(String.valueOf(user.getId()))
                .claim(TYPE_CLAIM, ACCESS_TYPE)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusMillis(jwtProperties.getAccessTokenExpiration())))
                .signWith(signingKey)
                .compact();
    }

    /** Returns the user ID if the token is an authentic, unexpired access token. */
    public Optional<Long> verifyAccessToken(String token) {
        try {
            Claims claims = Jwts.parser().verifyWith(signingKey).build()
                    .parseSignedClaims(token).getPayload();
            if (!ACCESS_TYPE.equals(claims.get(TYPE_CLAIM, String.class))) {
                return Optional.empty();
            }
            return Optional.of(Long.valueOf(claims.getSubject()));
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("Rejected access token: {}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }
}
