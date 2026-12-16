package ebi.api_gateway.user.service;

import ebi.api_gateway.auth.repository.RefreshTokenRepository;
import ebi.api_gateway.exception.BusinessException;
import ebi.api_gateway.exception.ConflictException;
import ebi.api_gateway.exception.ResourceNotFoundException;
import ebi.api_gateway.user.dto.request.AssignRoleRequest;
import ebi.api_gateway.user.dto.request.UpdateUserRequest;
import ebi.api_gateway.user.dto.response.UserResponse;
import ebi.api_gateway.user.entity.Role;
import ebi.api_gateway.user.entity.User;
import ebi.api_gateway.user.mapper.UserMapper;
import ebi.api_gateway.user.repository.RoleRepository;
import ebi.api_gateway.user.repository.UserRepository;
import ebi.api_gateway.user.repository.UserSpecifications;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

/**
 * Handles user lifecycle and implements UserDetailsService for Spring Security.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserService implements UserDetailsService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final UserMapper userMapper;

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found with email: " + email));
    }

    /**
     * Search active users (excludes soft-deleted).
     * Admins typically don't need to see deleted users in the main list.
     */
    @Transactional(readOnly = true)
    public Page<UserResponse> getUsers(String search, Pageable pageable) {
        return userRepository.findAll(UserSpecifications.activeMatching(search), pageable)
                .map(userMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public UserResponse getUserById(Long id) {
        User user = findUserById(id);
        return userMapper.toResponse(user);
    }

    @Transactional(readOnly = true)
    public UserResponse getUserByEmail(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));
        return userMapper.toResponse(user);
    }

    @Transactional
    public UserResponse updateUser(Long id, UpdateUserRequest request) {
        User user = findUserById(id);
        
        // Prevent updates to deleted users
        if (user.isDeleted()) {
            throw new BusinessException("Cannot update a deleted user");
        }
        
        user.setFirstName(request.getFirstName());
        user.setLastName(request.getLastName());
        User saved = userRepository.save(user);
        log.info("User {} updated", saved.getId());
        return userMapper.toResponse(saved);
    }

    @Transactional
    public UserResponse assignRole(Long userId, AssignRoleRequest request) {
        User user = findUserById(userId);
        
        // Prevent role assignment to deleted users
        if (user.isDeleted()) {
            throw new BusinessException("Cannot assign roles to a deleted user");
        }
        
        Role role = roleRepository.findByName(request.getRoleName())
                .orElseThrow(() -> new ResourceNotFoundException("Role", "name", request.getRoleName()));

        if (user.getRoles().contains(role)) {
            throw new BusinessException("User already has role: " + request.getRoleName());
        }

        user.getRoles().add(role);
        User saved = userRepository.save(user);
        log.info("Role {} assigned to user {}", role.getName(), user.getId());
        return userMapper.toResponse(saved);
    }

    @Transactional
    public UserResponse removeRole(Long userId, String roleName) {
        User user = findUserById(userId);
        
        // Prevent role removal from deleted users
        if (user.isDeleted()) {
            throw new BusinessException("Cannot remove roles from a deleted user");
        }
        
        Role role = roleRepository.findByName(roleName)
                .orElseThrow(() -> new ResourceNotFoundException("Role", "name", roleName));

        if (!user.getRoles().contains(role)) {
            throw new BusinessException("User does not have role: " + roleName);
        }

        if (Role.ADMIN.equals(roleName)) {
            requireAnotherAdmin(user);
        }
        user.getRoles().remove(role);
        User saved = userRepository.save(user);
        log.info("Role {} removed from user {}", role.getName(), user.getId());
        return userMapper.toResponse(saved);
    }

    @Transactional
    public void toggleUserEnabled(Long id, boolean enabled) {
        User user = findUserById(id);
        
        // Prevent re-enabling deleted users
        if (user.isDeleted() && enabled) {
            throw new BusinessException("Cannot enable a deleted user. User must be restored first.");
        }
        
        if (!enabled) {
            requireAnotherAdmin(user);
            refreshTokenRepository.revokeAllUserTokens(user);
        }
        user.setEnabled(enabled);
        userRepository.save(user);
        log.info("User {} {}", user.getId(), enabled ? "enabled" : "disabled");
    }

    @Transactional
    public void deleteUser(Long id) {
        User user = findUserById(id);
        
        // Idempotent soft-delete
        if (user.isDeleted()) {
            log.info("User {} already deleted, skipping", user.getId());
            return;
        }
        
        requireAnotherAdmin(user);

        // Soft-delete: preserve the user row for audit trail integrity
        user.setDeletedAt(OffsetDateTime.now());
        user.setEnabled(false);
        userRepository.save(user);
        // Revoke all outstanding refresh tokens immediately
        refreshTokenRepository.revokeAllUserTokens(user);
        log.info("User {} soft-deleted", user.getId());
    }

    /** Prevents locking everyone out of administration. */
    private void requireAnotherAdmin(User user) {
        boolean isActiveAdmin = user.isEnabled()
                && user.getRoles().stream().anyMatch(role -> Role.ADMIN.equals(role.getName()));
        if (isActiveAdmin && userRepository.countActiveWithRole(Role.ADMIN) <= 1) {
            throw new ConflictException("The last active administrator cannot be removed or disabled");
        }
    }

    private User findUserById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));
    }
}
