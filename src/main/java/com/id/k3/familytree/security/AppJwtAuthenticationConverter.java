package com.id.k3.familytree.security;

import lombok.RequiredArgsConstructor;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Resolves live user status, family membership, and per-controller authorities for validated JWTs
 * so permission changes, membership revocations, and account disables take effect immediately.
 */
@RequiredArgsConstructor
@Component
public class AppJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final AppUserDetailsService userDetailsService;

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        Long activeFamilyId = extractLongClaim(jwt, JwtTokenService.ACTIVE_FAMILY_ID_CLAIM);
        AppUserDetails userDetails = userDetailsService.loadForJwt(jwt.getSubject(), activeFamilyId);
        return UsernamePasswordAuthenticationToken.authenticated(
                userDetails, jwt, userDetails.getAuthorities());
    }

    private Long extractLongClaim(Jwt jwt, String claimName) {
        Object claim = jwt.getClaim(claimName);
        if (claim instanceof Number number) {
            return number.longValue();
        }
        return null;
    }
}
