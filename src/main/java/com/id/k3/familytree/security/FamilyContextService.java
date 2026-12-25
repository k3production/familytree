package com.id.k3.familytree.security;

import com.id.k3.familytree.common.DomainValidationException;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.family.FamilyRepository;
import com.id.k3.familytree.user.UserRole;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/**
 * Resolves the active family tenant context and role classification for the current authenticated user.
 */
@RequiredArgsConstructor
@Service
public class FamilyContextService {

    private final FamilyRepository familyRepository;

    public Optional<Long> getCurrentFamilyId() {
        return getCurrentUserDetails().map(AppUserDetails::getActiveFamilyId);
    }

    public Long requireCurrentFamilyId() {
        Optional<AppUserDetails> detailsOpt = getCurrentUserDetails();
        if (detailsOpt.isEmpty()) {
            throw new AccessDeniedException("Authentication is required");
        }
        AppUserDetails details = detailsOpt.get();
        Long activeFamilyId = details.getActiveFamilyId();
        if (activeFamilyId == null) {
            throw new DomainValidationException(
                    "No active family selected; call POST /auth/switch-family first");
        }
        if (details.isGlobalAdmin() && !familyRepository.existsById(activeFamilyId)) {
            throw new ResourceNotFoundException("Active family not found with id: " + activeFamilyId);
        }
        return activeFamilyId;
    }

    public boolean isGlobalAdmin() {
        return hasRole(UserRole.ADMIN);
    }

    public boolean isFamilyAdmin() {
        return hasRole(UserRole.FAMILY_ADMIN);
    }

    public Optional<AppUserDetails> getCurrentUserDetails() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return Optional.empty();
        }
        if (authentication.getPrincipal() instanceof AppUserDetails userDetails) {
            return Optional.of(userDetails);
        }
        return Optional.empty();
    }

    private boolean hasRole(UserRole role) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        String required = role.authority();
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            if (required.equals(authority.getAuthority())) {
                return true;
            }
        }
        return false;
    }
}
