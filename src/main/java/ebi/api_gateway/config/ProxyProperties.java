package ebi.api_gateway.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.Map;

/**
 * Settings for calls to downstream services.
 *
 * @param routeUris     target URI by route ID; a non-blank entry overrides the database
 * @param maxConnectionsPerHost limits how many request threads one slow service can occupy
 */
@Validated
@ConfigurationProperties(prefix = "gateway")
public record ProxyProperties(
        @DefaultValue Map<String, String> routeUris,
        @NotNull @DefaultValue("5s") Duration connectTimeout,
        @NotNull @DefaultValue("30s") Duration responseTimeout,
        @Min(1) @DefaultValue("200") int maxConnections,
        @Min(1) @DefaultValue("50") int maxConnectionsPerHost,
        @NotNull @DefaultValue("10MB") DataSize maxRequestBody,
        @NotNull @DefaultValue CircuitBreaker circuitBreaker) {

    public record CircuitBreaker(
            @Min(1) @Max(100) @DefaultValue("50") float failureRateThreshold,
            @Min(1) @DefaultValue("20") int slidingWindowSize,
            @Min(1) @DefaultValue("10") int minimumCalls,
            @NotNull @DefaultValue("30s") Duration openDuration) {
    }
}
