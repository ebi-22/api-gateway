package ebi.api_gateway.security;

import ebi.api_gateway.user.entity.User;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Spring Security bean used in @PreAuthorize expressions.
 * E.g. @PreAuthorize("@userSecurity.isCurrentUser(#id)")
 */
@Slf4j
@Component("userSecurity")
public class UserSecurity {

    public boolean isCurrentUser(Long userId) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        if (authentication.getPrincipal() instanceof User user) {
            return user.getId().equals(userId);
        }
        return false;
    }
}
