package ebi.api_gateway.logging.service;

import ebi.api_gateway.config.AsyncConfig;
import ebi.api_gateway.logging.entity.AuditLog;
import ebi.api_gateway.logging.repository.AuditLogRepository;
import ebi.api_gateway.logging.repository.AuditLogSpecifications;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

/**
 * Persists audit log entries asynchronously so the HTTP response is not delayed.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;

    /**
     * Fire-and-forget write; failures are logged but never reach the HTTP response.
     * Client-controlled values are cut to the column size, as an oversized value would
     * otherwise let a request go unrecorded.
     */
    @Async(AsyncConfig.AUDIT_EXECUTOR)
    public void log(String requestId, String userEmail, String method,
                    String uri, int statusCode, String clientIp, long durationMs) {
        try {
            auditLogRepository.save(AuditLog.builder()
                    .requestId(requestId)
                    .userEmail(userEmail)
                    .method(truncate(method, 10))
                    .uri(truncate(uri, 1000))
                    .statusCode(statusCode)
                    .clientIp(truncate(clientIp, 45))
                    .durationMs((int) Math.min(durationMs, Integer.MAX_VALUE))
                    .build());
        } catch (RuntimeException e) {
            log.error("Failed to persist audit log entry for request {}", requestId, e);
        }
    }

    private static String truncate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    @Transactional(readOnly = true)
    public Page<AuditLog> search(String userEmail, Integer statusCode,
                                  OffsetDateTime from, OffsetDateTime to,
                                  Pageable pageable) {
        return auditLogRepository.findAll(
                AuditLogSpecifications.matching(userEmail, statusCode, from, to), pageable);
    }
}
