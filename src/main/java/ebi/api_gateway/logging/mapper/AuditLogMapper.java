package ebi.api_gateway.logging.mapper;

import ebi.api_gateway.logging.dto.response.AuditLogResponse;
import ebi.api_gateway.logging.entity.AuditLog;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface AuditLogMapper {

    AuditLogResponse toResponse(AuditLog auditLog);
}
