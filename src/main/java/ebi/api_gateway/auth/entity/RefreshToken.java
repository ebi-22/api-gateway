package ebi.api_gateway.auth.entity;

import ebi.api_gateway.common.entity.BaseAuditEntity;
import ebi.api_gateway.user.entity.User;
import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;

/**
 * Persisted refresh token supporting rotation and explicit revocation.
 * The CHECK constraint in the DB enforces that revoked_at is always set
 * together with revoked = true.
 */
@Entity
@Table(name = "refresh_tokens")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RefreshToken extends BaseAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    /** The signed JWT string — treat as a secret at rest. */
    @Column(name = "token", nullable = false, unique = true, length = 512)
    private String token;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "expires_at", nullable = false)
    private OffsetDateTime expiresAt;

    @Column(name = "revoked", nullable = false)
    @Builder.Default
    private boolean revoked = false;

    /** Must be set whenever revoked is set to true. Enforced by DB CHECK constraint. */
    @Column(name = "revoked_at")
    private OffsetDateTime revokedAt;

    public boolean isExpired() {
        return OffsetDateTime.now().isAfter(expiresAt);
    }

    public boolean isValid() {
        return !revoked && !isExpired();
    }

    /** Revoke this token, recording the exact revocation timestamp. */
    public void revoke() {
        this.revoked = true;
        this.revokedAt = OffsetDateTime.now();
    }
}
