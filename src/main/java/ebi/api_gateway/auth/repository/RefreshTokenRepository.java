package ebi.api_gateway.auth.repository;

import ebi.api_gateway.auth.entity.RefreshToken;
import ebi.api_gateway.user.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    Optional<RefreshToken> findByToken(String token);

    /**
     * Revokes (does NOT delete) all active tokens for a given user.
     * Used on logout and before issuing a new token pair.
     */
    @Modifying
    @Query("UPDATE RefreshToken rt SET rt.revoked = true, rt.revokedAt = CURRENT_TIMESTAMP " +
           "WHERE rt.user = :user AND rt.revoked = false")
    void revokeAllUserTokens(@Param("user") User user);

    /**
     * Physically removes tokens that are expired OR revoked.
     * Called by TokenCleanupScheduler. Returns the number of deleted rows.
     */
    @Modifying
    @Query("DELETE FROM RefreshToken rt " +
           "WHERE rt.revoked = true OR rt.expiresAt < CURRENT_TIMESTAMP")
    int deleteExpiredAndRevoked();

    /** Hard-delete all tokens for a user (e.g. when the user account is deleted). */
    @Modifying
    @Query("DELETE FROM RefreshToken rt WHERE rt.user = :user")
    void deleteAllByUser(@Param("user") User user);
}
