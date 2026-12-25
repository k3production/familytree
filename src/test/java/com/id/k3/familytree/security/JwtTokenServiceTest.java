package com.id.k3.familytree.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.id.k3.familytree.config.JwtProperties;
import com.id.k3.familytree.config.SecurityConfig;
import com.id.k3.familytree.family.Family;
import com.id.k3.familytree.user.AccessLevel;
import com.id.k3.familytree.user.AppUser;
import com.id.k3.familytree.user.ControllerModule;
import com.id.k3.familytree.user.FamilyMembership;
import com.id.k3.familytree.user.FamilyRole;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.util.ReflectionTestUtils;

class JwtTokenServiceTest {

    @Test
    void issuesAndDecodesValidHs256JwtWithExpectedClaims() {
        JwtProperties properties = new JwtProperties(
                "test-secret-key-with-more-than-32-characters-for-hs256", "familytree", Duration.ofMinutes(30));
        SecurityConfig securityConfig = new SecurityConfig();
        JwtEncoder encoder = securityConfig.jwtEncoder(properties);
        JwtDecoder decoder = securityConfig.jwtDecoder(properties);

        JwtTokenService tokenService = new JwtTokenService(encoder, properties);
        Family family = new Family("Family A", null);
        ReflectionTestUtils.setField(family, "id", 5L);
        AppUser user = new AppUser("alice", "hash", "Alice", "alice@example.com", false, true);
        FamilyMembership membership = new FamilyMembership(
                user, family, FamilyRole.USER, null, Map.of(ControllerModule.PERSON, AccessLevel.READ));
        AppUserDetails userDetails = AppUserDetails.forMembership(user, membership);

        JwtTokenService.IssuedToken issued = tokenService.issueToken(userDetails);

        assertThat(issued.expiresInSeconds()).isEqualTo(1800L);
        assertThat(issued.activeFamilyId()).isEqualTo(5L);
        assertThat(issued.authorities()).containsExactly("ACCESS_PERSON_READ", "ROLE_USER");

        Jwt decoded = decoder.decode(issued.tokenValue());
        assertThat(decoded.getSubject()).isEqualTo("alice");
        assertThat(decoded.getClaimAsString("iss")).isEqualTo("familytree");
        assertThat(decoded.getClaimAsString("role")).isEqualTo("USER");
        assertThat((Long) decoded.getClaim(JwtTokenService.ACTIVE_FAMILY_ID_CLAIM)).isEqualTo(5L);
        assertThat(decoded.getClaimAsStringList("authorities"))
                .containsExactly("ACCESS_PERSON_READ", "ROLE_USER");
    }
}
