package ebi.api_gateway.user.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.OffsetDateTime;
import java.util.Set;

@Getter
@Builder
public class UserResponse {

    private Long id;
    private String email;
    private String firstName;
    private String lastName;
    private boolean enabled;
    private boolean accountLocked;
    private Set<String> roles;
    private OffsetDateTime deletedAt;  // NULL = active; non-null = soft-deleted
    private OffsetDateTime createdDateTime;
    private OffsetDateTime updatedDateTime;
}
