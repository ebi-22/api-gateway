package ebi.api_gateway.logging;

import ebi.api_gateway.logging.entity.AuditLog;
import ebi.api_gateway.logging.repository.AuditLogRepository;
import ebi.api_gateway.logging.service.AuditLogService;
import ebi.api_gateway.support.PostgresIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;

import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AuditLogSearchTest extends PostgresIntegrationTest {

    private static final OffsetDateTime NOW = OffsetDateTime.now();

    @Autowired
    private AuditLogRepository repository;
    @Autowired
    private AuditLogService service;

    @BeforeEach
    void seed() {
        save("old", "a@example.com", 200, NOW.minusDays(2));
        save("new", "b@example.com", 500, NOW);
    }

    @Test
    void returnsEverythingWhenNoFilterIsGiven() {
        assertThat(search(null, null, null, null)).containsExactlyInAnyOrder("old", "new");
    }

    @Test
    void appliesEachFilter() {
        assertThat(search("a@example.com", null, null, null)).containsExactly("old");
        assertThat(search(null, 500, null, null)).containsExactly("new");
        assertThat(search(null, null, NOW.minusDays(1), null)).containsExactly("new");
        assertThat(search(null, null, null, NOW.minusDays(1))).containsExactly("old");
    }

    private List<String> search(String email, Integer status, OffsetDateTime from, OffsetDateTime to) {
        return service.search(email, status, from, to, PageRequest.of(0, 10))
                .map(AuditLog::getRequestId).getContent();
    }

    private void save(String requestId, String email, int status, OffsetDateTime at) {
        repository.save(AuditLog.builder().requestId(requestId).userEmail(email).method("GET")
                .uri("/x").statusCode(status).clientIp("::1").durationMs(1).createdDateTime(at).build());
    }
}
