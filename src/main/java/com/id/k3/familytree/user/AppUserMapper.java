package com.id.k3.familytree.user;

import com.id.k3.familytree.security.dto.UserFamilyMembershipSummary;
import com.id.k3.familytree.user.dto.UserResponse;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * Maps {@link AppUser} and its {@link FamilyMembership}s into {@link UserResponse}.
 */
@Component
public class AppUserMapper {

    public UserResponse toResponse(AppUser user, List<FamilyMembership> memberships, Long contextFamilyId) {
        List<FamilyMembership> safeMemberships = memberships == null ? List.of() : memberships;
        List<UserFamilyMembershipSummary> summaries = safeMemberships.stream()
                .map(m -> new UserFamilyMembershipSummary(
                        m.getId(),
                        m.getFamily().getId(),
                        m.getFamily().getName(),
                        m.getRole(),
                        m.getPersonId()))
                .toList();

        if (user.isGlobalAdmin()) {
            return new UserResponse(
                    user.getId(),
                    user.getUsername(),
                    user.getFullName(),
                    user.getEmail(),
                    true,
                    UserRole.ADMIN,
                    user.isEnabled(),
                    user.getFailedLoginAttempts(),
                    user.isLocked(),
                    user.getLockedAt(),
                    user.isMustChangePassword(),
                    null,
                    null,
                    Map.of(),
                    summaries,
                    user.getCreatedAt(),
                    user.getUpdatedAt());
        }

        FamilyMembership primary = resolvePrimaryMembership(safeMemberships, contextFamilyId);
        return new UserResponse(
                user.getId(),
                user.getUsername(),
                user.getFullName(),
                user.getEmail(),
                false,
                primary != null ? primary.getRole().toUserRole() : UserRole.USER,
                user.isEnabled(),
                user.getFailedLoginAttempts(),
                user.isLocked(),
                user.getLockedAt(),
                user.isMustChangePassword(),
                primary != null ? primary.getFamily().getId() : null,
                primary != null ? primary.getPersonId() : null,
                primary != null ? primary.getControllerAccess() : Map.of(),
                summaries,
                user.getCreatedAt(),
                user.getUpdatedAt());
    }

    private FamilyMembership resolvePrimaryMembership(List<FamilyMembership> memberships, Long contextFamilyId) {
        if (memberships.isEmpty()) {
            return null;
        }
        if (contextFamilyId != null) {
            for (FamilyMembership membership : memberships) {
                if (Objects.equals(membership.getFamily().getId(), contextFamilyId)) {
                    return membership;
                }
            }
        }
        return memberships.size() == 1 ? memberships.getFirst() : null;
    }
}
