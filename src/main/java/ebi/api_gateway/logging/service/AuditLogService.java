package ebi.api_gateway.logging.service;

import ebi.api_gateway.logging.entity.AuditLog;
import ebi.api_gateway.logging.repository.AuditLogRepository;
import ebi.api_gateway.logging.repository.AuditLogSpecifications;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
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
     * Fire-and-forget async log write. Runs in a separate transaction.
     * Failures are logged but never propagated to the HTTP response.
     */
    @Async
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void log(String requestId, String userEmail, String method,
                    String uri, int statusCode, String clientIp, long durationMs) {
        try {
            AuditLog entry = AuditLog.builder()
                    .requestId(requestId)
                    .userEmail(userEmail)
                    .method(method)
                    .uri(uri)
                    .statusCode(statusCode)
                    .clientIp(clientIp)
                    .durationMs((int) Math.min(durationMs, Integer.MAX_VALUE))
                    .build();
            auditLogRepository.save(entry);
        } catch (Exception e) {
            log.error("Failed to persist audit log entry: {}", e.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public Page<AuditLog> search(String userEmail, Integer statusCode,
                                  OffsetDateTime from, OffsetDateTime to,
                                  Pageable pageable) {
        return auditLogRepository.findAll(
                AuditLogSpecifications.matching(userEmail, statusCode, from, to), pageable);
    }
}
