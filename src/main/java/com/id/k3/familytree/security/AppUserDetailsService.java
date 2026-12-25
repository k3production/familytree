package com.id.k3.familytree.security;

import com.id.k3.familytree.user.AppUser;
import com.id.k3.familytree.user.AppUserRepository;
import com.id.k3.familytree.user.FamilyMembership;
import com.id.k3.familytree.user.FamilyMembershipRepository;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads application users and their active family membership authorities for Spring Security.
 */
@RequiredArgsConstructor
@Service
public class AppUserDetailsService implements UserDetailsService {

    private final AppUserRepository userRepository;
    private final FamilyMembershipRepository membershipRepository;

    @Override
    @Transactional(readOnly = true)
    public AppUserDetails loadUserByUsername(String username) {
        AppUser user = findUserOrThrow(username);
        if (user.isGlobalAdmin()) {
            return AppUserDetails.forGlobalAdmin(user, null);
        }
        List<FamilyMembership> memberships = membershipRepository.findByUserIdOrderByFamilyIdAsc(user.getId());
        if (memberships.size() == 1) {
            return AppUserDetails.forMembership(user, memberships.getFirst());
        }
        return AppUserDetails.withoutActiveFamily(user);
    }

    @Transactional(readOnly = true)
    public AppUserDetails loadForJwt(String username, Long activeFamilyId) {
        AppUser user = findUserOrThrow(username);
        if (!user.isEnabled()) {
            throw new DisabledException("User account is disabled");
        }
        if (user.isGlobalAdmin()) {
            return AppUserDetails.forGlobalAdmin(user, activeFamilyId);
        }
        if (activeFamilyId == null) {
            return AppUserDetails.withoutActiveFamily(user);
        }
        FamilyMembership membership = membershipRepository
                .findByUserIdAndFamilyId(user.getId(), activeFamilyId)
                .orElseThrow(() -> new AccessDeniedException(
                        "User does not belong to family with id: " + activeFamilyId));
        return AppUserDetails.forMembership(user, membership);
    }

    private AppUser findUserOrThrow(String username) {
        if (username == null || username.isBlank()) {
            throw new UsernameNotFoundException("Username must not be blank");
        }
        String normalized = username.trim().toLowerCase(Locale.ROOT);
        return userRepository
                .findByUsernameIgnoreCase(normalized)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + normalized));
    }
}
