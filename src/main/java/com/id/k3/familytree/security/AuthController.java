package com.id.k3.familytree.security;

import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.family.FamilyRepository;
import com.id.k3.familytree.security.JwtTokenService.IssuedToken;
import com.id.k3.familytree.security.dto.AuthTokenResponse;
import com.id.k3.familytree.security.dto.ChangePasswordRequest;
import com.id.k3.familytree.security.dto.LoginRequest;
import com.id.k3.familytree.security.dto.SwitchFamilyRequest;
import com.id.k3.familytree.security.dto.UserFamilyMembershipSummary;
import com.id.k3.familytree.user.AppUser;
import com.id.k3.familytree.user.AppUserRepository;
import com.id.k3.familytree.user.FamilyMembership;
import com.id.k3.familytree.user.FamilyMembershipRepository;
import com.id.k3.familytree.user.UserService;
import com.id.k3.familytree.user.dto.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for JWT login, family switching, and retrieving the authenticated user's profile.
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/auth")
@Tag(name = "Authentication", description = "JWT login, family switching, and current user profile")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final LoginAttemptService loginAttemptService;
    private final JwtTokenService jwtTokenService;
    private final UserService userService;
    private final AppUserRepository userRepository;
    private final FamilyRepository familyRepository;
    private final FamilyMembershipRepository membershipRepository;

    @PostMapping("/login")
    @Operation(summary = "Authenticate and issue a JWT access token")
    @SecurityRequirements
    public ResponseEntity<AuthTokenResponse> login(@Valid @RequestBody LoginRequest request) {
        String normalizedUsername = request.username().trim().toLowerCase(Locale.ROOT);
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(normalizedUsername, request.password()));
        } catch (BadCredentialsException ex) {
            loginAttemptService.recordFailure(normalizedUsername);
            throw ex;
        }
        loginAttemptService.recordSuccess(normalizedUsername);

        AppUserDetails principal = (AppUserDetails) authentication.getPrincipal();
        List<FamilyMembership> memberships = loadMemberships(principal);

        if (request.familyId() != null) {
            principal = resolvePrincipalForFamily(principal, request.familyId(), memberships);
        }

        IssuedToken issued = jwtTokenService.issueToken(principal);
        return ResponseEntity.ok(toTokenResponse(principal, issued, toSummaries(memberships)));
    }

    @PostMapping("/switch-family")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Switch active family context and issue a new JWT")
    public ResponseEntity<AuthTokenResponse> switchFamily(
            @RequestBody(required = false) SwitchFamilyRequest request,
            Authentication authentication) {
        Long targetFamilyId = request != null ? request.familyId() : null;
        AppUserDetails current = (AppUserDetails) authentication.getPrincipal();
        List<FamilyMembership> memberships = loadMemberships(current);

        AppUserDetails switched = resolvePrincipalForFamily(current, targetFamilyId, memberships);
        IssuedToken issued = jwtTokenService.issueToken(switched, switched.getActiveFamilyId());

        return ResponseEntity.ok(toTokenResponse(switched, issued, toSummaries(memberships)));
    }

    @GetMapping("/me")
    @Operation(summary = "Get the currently authenticated user's profile and family memberships")
    public ResponseEntity<UserResponse> currentUser(Authentication authentication) {
        return ResponseEntity.ok(userService.getByUsername(authentication.getName()));
    }

    @PostMapping("/change-password")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Change the currently authenticated user's own password")
    public ResponseEntity<Void> changePassword(
            @Valid @RequestBody ChangePasswordRequest request, Authentication authentication) {
        userService.changeOwnPassword(authentication.getName(), request);
        return ResponseEntity.noContent().build();
    }

    private List<FamilyMembership> loadMemberships(AppUserDetails principal) {
        if (principal.isGlobalAdmin() || principal.getId() == null) {
            return List.of();
        }
        return membershipRepository.findByUserIdOrderByFamilyIdAsc(principal.getId());
    }

    private AppUserDetails resolvePrincipalForFamily(
            AppUserDetails current, Long targetFamilyId, List<FamilyMembership> memberships) {
        if (current.isGlobalAdmin()) {
            if (targetFamilyId != null && !familyRepository.existsById(targetFamilyId)) {
                throw new ResourceNotFoundException("Family not found with id: " + targetFamilyId);
            }
            return current.withActiveFamilyId(targetFamilyId);
        }

        if (targetFamilyId == null) {
            AppUser user = loadUserOrThrow(current.getId());
            return AppUserDetails.withoutActiveFamily(user);
        }

        FamilyMembership targetMembership = memberships.stream()
                .filter(m -> targetFamilyId.equals(m.getFamily().getId()))
                .findFirst()
                .orElseThrow(() -> new AccessDeniedException(
                        "You are not a member of family with id: " + targetFamilyId));

        AppUser user = loadUserOrThrow(current.getId());
        return AppUserDetails.forMembership(user, targetMembership);
    }

    private AppUser loadUserOrThrow(Long userId) {
        return userRepository
                .findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
    }

    private List<UserFamilyMembershipSummary> toSummaries(List<FamilyMembership> memberships) {
        return memberships.stream()
                .map(m -> new UserFamilyMembershipSummary(
                        m.getId(),
                        m.getFamily().getId(),
                        m.getFamily().getName(),
                        m.getRole(),
                        m.getPersonId()))
                .toList();
    }

    private AuthTokenResponse toTokenResponse(
            AppUserDetails principal, IssuedToken issued, List<UserFamilyMembershipSummary> memberships) {
        return new AuthTokenResponse(
                issued.tokenValue(),
                "Bearer",
                issued.expiresInSeconds(),
                principal.getUsername(),
                principal.isGlobalAdmin(),
                principal.isMustChangePassword(),
                principal.getRole(),
                issued.activeFamilyId(),
                principal.getPersonId(),
                issued.authorities(),
                memberships);
    }
}
