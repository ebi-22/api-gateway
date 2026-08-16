package ebi.api_gateway.user.repository;

import ebi.api_gateway.user.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    /**
     * Find active (non-deleted) user by email.
     * Used for authentication — deleted users must not be able to log in.
     */
    @Query("SELECT u FROM User u WHERE u.email = :email AND u.deletedAt IS NULL")
    Optional<User> findByEmail(@Param("email") String email);

    /**
     * Check if an active user exists with the given email.
     * Used during registration to prevent duplicate accounts.
     */
    @Query("SELECT CASE WHEN COUNT(u) > 0 THEN true ELSE false END " +
           "FROM User u WHERE u.email = :email AND u.deletedAt IS NULL")
    boolean existsByEmail(@Param("email") String email);

    /**
     * Admin search across all users — includes soft-deleted users.
     * Deleted users are identifiable by non-null deletedAt in the DTO.
     * Escapes JPQL wildcards in search input.
     */
    @Query("SELECT u FROM User u WHERE " +
           "(:search IS NULL OR " +
           " LOWER(u.email) LIKE LOWER(CONCAT('%', REPLACE(REPLACE(:search, '\\\\', '\\\\\\\\'), '%', '\\\\%'), '%')) OR " +
           " LOWER(u.firstName) LIKE LOWER(CONCAT('%', REPLACE(REPLACE(:search, '\\\\', '\\\\\\\\'), '%', '\\\\%'), '%')) OR " +
           " LOWER(u.lastName) LIKE LOWER(CONCAT('%', REPLACE(REPLACE(:search, '\\\\', '\\\\\\\\'), '%', '\\\\%'), '%')))")
    Page<User> searchUsers(@Param("search") String search, Pageable pageable);

    /**
     * Admin search excluding soft-deleted users.
     * Use this for most admin UIs where deleted users should be hidden by default.
     */
    @Query("SELECT u FROM User u WHERE u.deletedAt IS NULL AND " +
           "(:search IS NULL OR " +
           " LOWER(u.email) LIKE LOWER(CONCAT('%', REPLACE(REPLACE(:search, '\\\\', '\\\\\\\\'), '%', '\\\\%'), '%')) OR " +
           " LOWER(u.firstName) LIKE LOWER(CONCAT('%', REPLACE(REPLACE(:search, '\\\\', '\\\\\\\\'), '%', '\\\\%'), '%')) OR " +
           " LOWER(u.lastName) LIKE LOWER(CONCAT('%', REPLACE(REPLACE(:search, '\\\\', '\\\\\\\\'), '%', '\\\\%'), '%')))")
    Page<User> searchActiveUsers(@Param("search") String search, Pageable pageable);
}
