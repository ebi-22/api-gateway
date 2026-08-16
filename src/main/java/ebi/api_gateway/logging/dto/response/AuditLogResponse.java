package ebi.api_gateway.logging.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.OffsetDateTime;

@Getter
@Builder
public class AuditLogResponse {

    private Long id;
    private String requestId;
    private String userEmail;
    private String method;
    private String uri;
    private Integer statusCode;
    private String clientIp;
    private Integer durationMs;
    private OffsetDateTime createdDateTime;
}
