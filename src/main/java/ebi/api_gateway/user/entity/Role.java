package ebi.api_gateway.user.entity;

import ebi.api_gateway.common.entity.BaseAuditEntity;
import jakarta.persistence.*;
import lombok.*;

/**
 * Role entity - e.g. ROLE_ADMIN, ROLE_USER.
 */
@Entity
@Table(name = "roles")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Role extends BaseAuditEntity {

    public static final String ADMIN = "ROLE_ADMIN";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "name", nullable = false, unique = true, length = 50)
    private String name;

    @Column(name = "description", length = 255)
    private String description;
}
