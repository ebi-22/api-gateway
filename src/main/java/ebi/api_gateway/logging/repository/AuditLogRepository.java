package ebi.api_gateway.logging.repository;

import ebi.api_gateway.logging.entity.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    @Query("SELECT a FROM AuditLog a WHERE " +
           "(:userEmail IS NULL OR a.userEmail = :userEmail) AND " +
           "(:statusCode IS NULL OR a.statusCode = :statusCode) AND " +
           "(:from IS NULL OR a.createdDateTime >= :from) AND " +
           "(:to IS NULL OR a.createdDateTime <= :to) " +
           "ORDER BY a.createdDateTime DESC")
    Page<AuditLog> search(@Param("userEmail") String userEmail,
                          @Param("statusCode") Integer statusCode,
                          @Param("from") OffsetDateTime from,
                          @Param("to") OffsetDateTime to,
                          Pageable pageable);
}
