package ebi.api_gateway.logging.controller;

import ebi.api_gateway.common.response.ApiResponse;
import ebi.api_gateway.common.response.PagedResponse;
import ebi.api_gateway.logging.dto.response.AuditLogResponse;
import ebi.api_gateway.logging.mapper.AuditLogMapper;
import ebi.api_gateway.logging.service.AuditLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;

/**
 * Admin endpoint for querying persisted audit logs.
 */
@RestController
@RequestMapping("/api/v1/audit-logs")
@RequiredArgsConstructor
@Tag(name = "Audit Logs", description = "Search and retrieve request audit logs")
public class AuditLogController {

    private final AuditLogService auditLogService;
    private final AuditLogMapper auditLogMapper;

    @GetMapping
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    @Operation(summary = "Search audit logs",
               description = "Filter by user email, HTTP status code, and date range")
    public ResponseEntity<PagedResponse<AuditLogResponse>> search(
            @RequestParam(required = false) String userEmail,
            @RequestParam(required = false) Integer statusCode,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {

        PageRequest pageable = PageRequest.of(page, size,
                Sort.by("createdDateTime", "id").descending());

        Page<AuditLogResponse> result = auditLogService
                .search(userEmail, statusCode, from, to, pageable)
                .map(auditLogMapper::toResponse);

        return ResponseEntity.ok(PagedResponse.of(
                result.getContent(), page, size,
                result.getTotalElements(), result.getTotalPages()));
    }
}
