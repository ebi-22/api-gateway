package ebi.api_gateway.user.repository;

import ebi.api_gateway.user.entity.User;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    /**
     * Find active (non-deleted) user by email.
     * Used for authentication — deleted users must not be able to log in.
     */
    @EntityGraph(attributePaths = "roles")
    @Query("SELECT u FROM User u WHERE u.email = :email AND u.deletedAt IS NULL")
    Optional<User> findByEmail(@Param("email") String email);

    /**
     * Check if an active user exists with the given email.
     * Used during registration to prevent duplicate accounts.
     */
    @Query("SELECT CASE WHEN COUNT(u) > 0 THEN true ELSE false END " +
           "FROM User u WHERE u.email = :email AND u.deletedAt IS NULL")
    boolean existsByEmail(@Param("email") String email);

    /** Loads roles eagerly: the result is used as a security principal outside any transaction. */
    @EntityGraph(attributePaths = "roles")
    Optional<User> findWithRolesById(Long id);

    @Query("SELECT COUNT(u) FROM User u JOIN u.roles r " +
           "WHERE r.name = :roleName AND u.enabled = true AND u.deletedAt IS NULL")
    long countActiveWithRole(@Param("roleName") String roleName);
}
