package ebi.api_gateway.logging.entity;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;

/**
 * Immutable audit log entry for every HTTP request passing through the gateway.
 * Never update or delete rows — this table is an append-only audit trail.
 * Archive old partitions according to your data retention policy.
 */
@Entity
@Table(name = "audit_logs")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "request_id", length = 100)
    private String requestId;

    @Column(name = "user_email", length = 255)
    private String userEmail;

    @Column(name = "method", nullable = false, length = 10)
    private String method;

    @Column(name = "uri", nullable = false, length = 1000)
    private String uri;

    /** HTTP status code (100–599). Maps to SMALLINT in PostgreSQL. */
    @Column(name = "status_code")
    @JdbcTypeCode(SqlTypes.SMALLINT)
    private Integer statusCode;

    /** Client IP address — supports both IPv4 and full IPv6 notation (up to 45 chars). */
    @Column(name = "client_ip", length = 45)
    private String clientIp;

    /** End-to-end request duration in milliseconds. */
    @Column(name = "duration_ms")
    private Integer durationMs;

    @Column(name = "created_date_time", nullable = false)
    @Builder.Default
    private OffsetDateTime createdDateTime = OffsetDateTime.now();
}
