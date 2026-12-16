package ebi.api_gateway.logging.repository;

import ebi.api_gateway.logging.entity.AuditLog;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds audit log filters from only the criteria that were supplied.
 * A static "(:param IS NULL OR ...)" query fails on PostgreSQL because the type of an
 * untyped null parameter cannot be determined, and it also defeats index usage.
 */
public final class AuditLogSpecifications {

    private AuditLogSpecifications() {
    }

    public static Specification<AuditLog> matching(String userEmail, Integer statusCode,
                                                   OffsetDateTime from, OffsetDateTime to) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (userEmail != null && !userEmail.isBlank()) {
                predicates.add(cb.equal(root.get("userEmail"), userEmail.trim()));
            }
            if (statusCode != null) {
                predicates.add(cb.equal(root.get("statusCode"), statusCode));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdDateTime"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdDateTime"), to));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
