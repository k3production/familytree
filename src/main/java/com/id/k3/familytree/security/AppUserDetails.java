package com.id.k3.familytree.security;

import com.id.k3.familytree.user.AccessLevel;
import com.id.k3.familytree.user.AppUser;
import com.id.k3.familytree.user.ControllerModule;
import com.id.k3.familytree.user.UserRole;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * Immutable Spring Security {@link UserDetails} projection built from {@link AppUser}.
 */
public final class AppUserDetails implements UserDetails {

    private final Long id;
    private final String username;
    private final String password;
    private final UserRole role;
    private final boolean enabled;
    private final Set<GrantedAuthority> authorities;

    private AppUserDetails(
            Long id,
            String username,
            String password,
            UserRole role,
            boolean enabled,
            Set<GrantedAuthority> authorities) {
        this.id = id;
        this.username = username;
        this.password = password;
        this.role = role;
        this.enabled = enabled;
        this.authorities = Set.copyOf(authorities);
    }

    public static AppUserDetails from(AppUser user) {
        Set<GrantedAuthority> granted = new LinkedHashSet<>();
        granted.add(new SimpleGrantedAuthority(user.getRole().authority()));

        if (user.getRole() == UserRole.ADMIN) {
            for (ControllerModule module : ControllerModule.values()) {
                granted.add(new SimpleGrantedAuthority(module.readAuthority()));
                granted.add(new SimpleGrantedAuthority(module.writeAuthority()));
            }
        } else {
            for (Map.Entry<ControllerModule, AccessLevel> entry : user.getControllerAccess().entrySet()) {
                for (String authority : entry.getValue().authoritiesFor(entry.getKey())) {
                    granted.add(new SimpleGrantedAuthority(authority));
                }
            }
        }

        return new AppUserDetails(
                user.getId(),
                user.getUsername(),
                user.getPasswordHash(),
                user.getRole(),
                user.isEnabled(),
                granted);
    }

    public Long getId() {
        return id;
    }

    public UserRole getRole() {
        return role;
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
}
