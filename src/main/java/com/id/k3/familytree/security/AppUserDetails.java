package com.id.k3.familytree.security;

import com.id.k3.familytree.user.AccessLevel;
import com.id.k3.familytree.user.AppUser;
import com.id.k3.familytree.user.ControllerModule;
import com.id.k3.familytree.user.FamilyMembership;
import com.id.k3.familytree.user.FamilyRole;
import com.id.k3.familytree.user.UserRole;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * Immutable Spring Security {@link UserDetails} projection built from {@link AppUser}
 * and optionally an active {@link FamilyMembership}.
 */
public final class AppUserDetails implements UserDetails {

    private final Long id;
    private final String username;
    private final String password;
    private final boolean globalAdmin;
    private final UserRole role;
    private final boolean enabled;
    private final boolean locked;
    private final boolean mustChangePassword;
    private final Long activeFamilyId;
    private final Long personId;
    private final Set<GrantedAuthority> authorities;

    private AppUserDetails(
            Long id,
            String username,
            String password,
            boolean globalAdmin,
            UserRole role,
            boolean enabled,
            boolean locked,
            boolean mustChangePassword,
            Long activeFamilyId,
            Long personId,
            Set<GrantedAuthority> authorities) {
        this.id = id;
        this.username = username;
        this.password = password;
        this.globalAdmin = globalAdmin;
        this.role = role;
        this.enabled = enabled;
        this.locked = locked;
        this.mustChangePassword = mustChangePassword;
        this.activeFamilyId = activeFamilyId;
        this.personId = personId;
        this.authorities = Set.copyOf(authorities);
    }

    public static AppUserDetails forGlobalAdmin(AppUser user, Long activeFamilyId) {
        Set<GrantedAuthority> granted = new LinkedHashSet<>();
        granted.add(new SimpleGrantedAuthority(UserRole.ADMIN.authority()));
        for (ControllerModule module : ControllerModule.values()) {
            granted.add(new SimpleGrantedAuthority(module.readAuthority()));
            granted.add(new SimpleGrantedAuthority(module.writeAuthority()));
        }
        return new AppUserDetails(
                user.getId(),
                user.getUsername(),
                user.getPasswordHash(),
                true,
                UserRole.ADMIN,
                user.isEnabled(),
                user.isLocked(),
                user.isMustChangePassword(),
                activeFamilyId,
                null,
                granted);
    }

    public static AppUserDetails forMembership(AppUser user, FamilyMembership membership) {
        Set<GrantedAuthority> granted = new LinkedHashSet<>();
        FamilyRole familyRole = membership.getRole();
        granted.add(new SimpleGrantedAuthority(familyRole.authority()));

        if (familyRole == FamilyRole.FAMILY_ADMIN) {
            for (ControllerModule module : ControllerModule.values()) {
                granted.add(new SimpleGrantedAuthority(module.readAuthority()));
                granted.add(new SimpleGrantedAuthority(module.writeAuthority()));
            }
        } else {
            for (Map.Entry<ControllerModule, AccessLevel> entry : membership.getControllerAccess().entrySet()) {
                for (String authority : entry.getValue().authoritiesFor(entry.getKey())) {
                    granted.add(new SimpleGrantedAuthority(authority));
                }
            }
        }

        return new AppUserDetails(
                user.getId(),
                user.getUsername(),
                user.getPasswordHash(),
                false,
                familyRole.toUserRole(),
                user.isEnabled(),
                user.isLocked(),
                user.isMustChangePassword(),
                membership.getFamily().getId(),
                membership.getPersonId(),
                granted);
    }

    public static AppUserDetails withoutActiveFamily(AppUser user) {
        Set<GrantedAuthority> granted = Set.of(new SimpleGrantedAuthority(UserRole.USER.authority()));
        return new AppUserDetails(
                user.getId(),
                user.getUsername(),
                user.getPasswordHash(),
                false,
                UserRole.USER,
                user.isEnabled(),
                user.isLocked(),
                user.isMustChangePassword(),
                null,
                null,
                granted);
    }

    public AppUserDetails withActiveFamilyId(Long newActiveFamilyId) {
        return new AppUserDetails(
                id,
                username,
                password,
                globalAdmin,
                role,
                enabled,
                locked,
                mustChangePassword,
                newActiveFamilyId,
                personId,
                authorities);
    }

    public Long getId() {
        return id;
    }

    public boolean isGlobalAdmin() {
        return globalAdmin;
    }

    public UserRole getRole() {
        return role;
    }

    public Long getActiveFamilyId() {
        return activeFamilyId;
    }

    public Long getPersonId() {
        return personId;
    }

    public boolean isMustChangePassword() {
        return mustChangePassword;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public boolean isAccountNonLocked() {
        return !locked;
    }
}
