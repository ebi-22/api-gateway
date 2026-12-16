package ebi.api_gateway.user.repository;

import ebi.api_gateway.user.entity.User;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.Locale;

public final class UserSpecifications {

    private static final char ESCAPE = '\\';

    private UserSpecifications() {
    }

    /** Non-deleted users, optionally filtered by a case-insensitive substring of email or name. */
    public static Specification<User> activeMatching(String search) {
        return (root, query, cb) -> {
            Predicate active = cb.isNull(root.get("deletedAt"));
            if (search == null || search.isBlank()) {
                return active;
            }
            String pattern = "%" + escapeLike(search.trim().toLowerCase(Locale.ROOT)) + "%";
            return cb.and(active, cb.or(
                    cb.like(cb.lower(root.get("email")), pattern, ESCAPE),
                    cb.like(cb.lower(root.get("firstName")), pattern, ESCAPE),
                    cb.like(cb.lower(root.get("lastName")), pattern, ESCAPE)));
        };
    }

    /** Treats LIKE wildcards in user input as literal characters. */
    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
