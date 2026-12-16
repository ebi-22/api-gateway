package ebi.api_gateway.security;

import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * Typed configuration properties for JWT settings.
 * Values come from environment variables or application.yaml.
 */
@Getter
@Setter
@Component
@Validated
@ConfigurationProperties(prefix = "jwt")
public class JwtProperties {

    /** HMAC-SHA256 signing secret - must be at least 256 bits (32 chars). */
    private String secret;

    /** Access token expiration in milliseconds. Default 15 min. */
    @Positive
    private long accessTokenExpiration = 900_000L;

    /** Refresh token expiration in milliseconds. Default 7 days. */
    @Positive
    private long refreshTokenExpiration = 604_800_000L;
}
