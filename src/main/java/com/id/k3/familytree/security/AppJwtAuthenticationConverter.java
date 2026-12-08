package com.id.k3.familytree.security;

import lombok.RequiredArgsConstructor;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Resolves live user status and per-controller authorities for validated JWTs so
 * permission changes and account disables take effect immediately.
 */
@RequiredArgsConstructor
@Component
public class AppJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final AppUserDetailsService userDetailsService;

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        AppUserDetails userDetails = userDetailsService.loadUserByUsername(jwt.getSubject());
        if (!userDetails.isEnabled()) {
            throw new DisabledException("User account is disabled");
        }
        return UsernamePasswordAuthenticationToken.authenticated(
                userDetails, jwt, userDetails.getAuthorities());
    }
}
