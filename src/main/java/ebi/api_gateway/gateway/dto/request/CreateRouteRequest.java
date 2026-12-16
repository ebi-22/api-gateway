package ebi.api_gateway.gateway.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CreateRouteRequest extends UpdateRouteRequest {

    @NotBlank(message = "Route ID is required")
    @Size(max = 100, message = "Route ID must be at most 100 characters")
    @Pattern(regexp = "[a-z0-9][a-z0-9-]*[a-z0-9]",
            message = "Route ID must have at least two characters: lowercase letters, digits and inner hyphens")
    private String routeId;
}
