package ebi.api_gateway.gateway.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** Everything about a route except its ID, which is immutable. */
@Getter
@Setter
public class UpdateRouteRequest {

    @NotBlank(message = "Service name is required")
    @Size(max = 100, message = "Service name must be at most 100 characters")
    private String serviceName;

    @NotBlank(message = "URI is required")
    @Size(max = 500, message = "URI must be at most 500 characters")
    private String uri;

    @NotBlank(message = "Path pattern is required")
    @Size(max = 500, message = "Path pattern must be at most 500 characters")
    @Pattern(regexp = "/api/v1/proxy/[^/].*", message = "Path pattern must start with /api/v1/proxy/<service>")
    private String pathPattern;

    @PositiveOrZero(message = "Strip prefix must be zero or positive")
    @Max(value = 50, message = "Strip prefix must be at most 50")
    private int stripPrefix = 0;

    @Size(max = 500, message = "Description must be at most 500 characters")
    private String description;
}
