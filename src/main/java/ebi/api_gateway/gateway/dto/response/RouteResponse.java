package ebi.api_gateway.gateway.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.OffsetDateTime;

@Getter
@Builder
public class RouteResponse {

    private Long id;
    private String routeId;
    private String serviceName;
    private String uri;
    private String pathPattern;
    private boolean enabled;
    private int stripPrefix;
    private String description;
    private OffsetDateTime createdDateTime;
    private OffsetDateTime updatedDateTime;
}
