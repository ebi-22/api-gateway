package ebi.api_gateway.gateway.entity;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import ebi.api_gateway.common.entity.BaseAuditEntity;
import jakarta.persistence.*;
import lombok.*;

/**
 * Persisted gateway route definition for dynamic routing configuration.
 */
@Entity
@Table(name = "gateway_routes")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GatewayRoute extends BaseAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "route_id", nullable = false, unique = true, length = 100)
    private String routeId;

    @Column(name = "service_name", nullable = false, length = 100)
    private String serviceName;

    @Column(name = "uri", nullable = false, length = 500)
    private String uri;

    @Column(name = "path_pattern", nullable = false, length = 500)
    private String pathPattern;

    @Column(name = "enabled", nullable = false)
    @Builder.Default
    private boolean enabled = true;

    @Column(name = "strip_prefix", nullable = false)
    @JdbcTypeCode(SqlTypes.SMALLINT)
    @Builder.Default
    private int stripPrefix = 0;

    @Column(name = "description", length = 500)
    private String description;
}
