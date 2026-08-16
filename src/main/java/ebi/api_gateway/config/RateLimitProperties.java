package ebi.api_gateway.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Typed configuration for rate limiting settings.
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "rate-limiting")
public class RateLimitProperties {

    private boolean enabled = true;

    /** Max requests per minute for general endpoints. */
    private int defaultRequestsPerMinute = 60;

    /** Stricter limit for auth endpoints to prevent brute-force. */
    private int authRequestsPerMinute = 10;
}
