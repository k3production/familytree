package com.id.k3.familytree.security;

import com.id.k3.familytree.config.JwtProperties;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/**
 * Issues signed HS256 JWT access tokens for authenticated users.
 */
@RequiredArgsConstructor
@Service
public class JwtTokenService {

    public static final String ACTIVE_FAMILY_ID_CLAIM = "activeFamilyId";

    private final JwtEncoder jwtEncoder;
    private final JwtProperties jwtProperties;

    public IssuedToken issueToken(AppUserDetails userDetails) {
        return issueToken(userDetails, userDetails.getActiveFamilyId());
    }

    public IssuedToken issueToken(AppUserDetails userDetails, Long activeFamilyId) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(jwtProperties.expiration());
        List<String> authorities = userDetails.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .sorted()
                .toList();

        JwtClaimsSet.Builder claimsBuilder = JwtClaimsSet.builder()
                .issuer(jwtProperties.issuer())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .subject(userDetails.getUsername())
                .claim("role", userDetails.getRole().name())
                .claim("authorities", authorities);

        if (activeFamilyId != null) {
            claimsBuilder.claim(ACTIVE_FAMILY_ID_CLAIM, activeFamilyId);
        }

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String tokenValue = jwtEncoder.encode(JwtEncoderParameters.from(header, claimsBuilder.build())).getTokenValue();

        return new IssuedToken(tokenValue, jwtProperties.expiration().toSeconds(), activeFamilyId, authorities);
    }

    public record IssuedToken(
            String tokenValue, long expiresInSeconds, Long activeFamilyId, List<String> authorities) {}
}
