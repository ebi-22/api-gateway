package ebi.api_gateway.security;

import ebi.api_gateway.user.entity.User;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "unit-test-signing-key-with-enough-entropy-123456";
    private static final User USER = User.builder().id(42L).email("ada@example.com").build();

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "too-short",
            "ThisIsAVeryLongSecretKeyForJWTSigningThatIsAtLeast256BitsLong!!!!"})
    void refusesMissingWeakOrPublishedSecrets(String secret) {
        assertThatThrownBy(() -> service(secret, 1000)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void roundTripsTheUserId() {
        JwtService service = service(SECRET, 60_000);
        assertThat(service.verifyAccessToken(service.generateAccessToken(USER))).contains(42L);
    }

    @Test
    void rejectsExpiredForeignAndMalformedTokens() {
        JwtService service = service(SECRET, 60_000);
        String foreign = service("another-signing-key-with-enough-entropy-123456", 60_000).generateAccessToken(USER);

        assertThat(service.verifyAccessToken(service(SECRET, -1000).generateAccessToken(USER))).isEmpty();
        assertThat(service.verifyAccessToken(foreign)).isEmpty();
        assertThat(service.verifyAccessToken("garbage")).isEmpty();
        assertThat(service.verifyAccessToken("")).isEmpty();
    }

    @Test
    void rejectsTokensThatAreNotAccessTokens() {
        String other = Jwts.builder().subject("42").claim("type", "refresh")
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
        assertThat(service(SECRET, 60_000).verifyAccessToken(other)).isEmpty();
    }

    private static JwtService service(String secret, long expirationMs) {
        JwtProperties properties = new JwtProperties();
        properties.setSecret(secret);
        properties.setAccessTokenExpiration(expirationMs);
        JwtService service = new JwtService(properties);
        service.init();
        return service;
    }
}
