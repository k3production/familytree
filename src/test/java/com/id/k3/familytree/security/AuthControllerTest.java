package com.id.k3.familytree.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.id.k3.familytree.config.SecurityConfig;
import com.id.k3.familytree.family.Family;
import com.id.k3.familytree.family.FamilyRepository;
import com.id.k3.familytree.security.JwtTokenService.IssuedToken;
import com.id.k3.familytree.security.dto.ChangePasswordRequest;
import com.id.k3.familytree.security.dto.UserFamilyMembershipSummary;
import com.id.k3.familytree.user.AccessLevel;
import com.id.k3.familytree.user.AppUser;
import com.id.k3.familytree.user.AppUserRepository;
import com.id.k3.familytree.user.ControllerModule;
import com.id.k3.familytree.user.FamilyMembership;
import com.id.k3.familytree.user.FamilyMembershipRepository;
import com.id.k3.familytree.user.FamilyRole;
import com.id.k3.familytree.user.UserRole;
import com.id.k3.familytree.user.UserService;
import com.id.k3.familytree.user.dto.UserResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = AuthController.class)
@Import({SecurityConfig.class, ProblemDetailSecurityHandlers.class})
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthenticationManager authenticationManager;

    @MockitoBean
    private LoginAttemptService loginAttemptService;

    @MockitoBean
    private JwtTokenService jwtTokenService;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private AppUserRepository userRepository;

    @MockitoBean
    private FamilyRepository familyRepository;

    @MockitoBean
    private FamilyMembershipRepository membershipRepository;

    @MockitoBean
    private AppJwtAuthenticationConverter appJwtAuthenticationConverter;

    @Test
    void loginReturnsBearerTokenAndMembershipsForValidCredentials() throws Exception {
        Family family = new Family("Family A", null);
        ReflectionTestUtils.setField(family, "id", 3L);
        AppUser user = new AppUser("alice", "hash", "Alice", "alice@example.com", false, true);
        ReflectionTestUtils.setField(user, "id", 2L);
        FamilyMembership membership = new FamilyMembership(
                user, family, FamilyRole.USER, 7L, Map.of(ControllerModule.PERSON, AccessLevel.READ));
        ReflectionTestUtils.setField(membership, "id", 11L);
        AppUserDetails principal = AppUserDetails.forMembership(user, membership);

        when(authenticationManager.authenticate(any()))
                .thenReturn(UsernamePasswordAuthenticationToken.authenticated(
                        principal, null, principal.getAuthorities()));
        when(membershipRepository.findByUserIdOrderByFamilyIdAsc(2L)).thenReturn(List.of(membership));
        when(jwtTokenService.issueToken(principal))
                .thenReturn(new IssuedToken("jwt-token-value", 3600L, 3L, List.of("ACCESS_PERSON_READ", "ROLE_USER")));

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "Alice",
                                  "password": "password123"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("jwt-token-value"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(3600))
                .andExpect(jsonPath("$.username").value("alice"))
                .andExpect(jsonPath("$.globalAdmin").value(false))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.activeFamilyId").value(3))
                .andExpect(jsonPath("$.personId").value(7))
                .andExpect(jsonPath("$.memberships[0].familyId").value(3));
        verify(loginAttemptService).recordSuccess("alice");
    }

    @Test
    void loginReturns401ProblemDetailForInvalidCredentialsAndRecordsFailure() throws Exception {
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("Bad credentials"));

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "alice",
                                  "password": "wrong"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.title").value("Unauthorized"));
        verify(loginAttemptService).recordFailure("alice");
    }

    @Test
    void loginReturns423ProblemDetailForLockedAccountWithoutIncrementingFailure() throws Exception {
        when(authenticationManager.authenticate(any())).thenThrow(new LockedException("User account is locked"));

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "alice",
                                  "password": "password123"
                                }
                                """))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.title").value("Account Locked"));
        verify(loginAttemptService, never()).recordFailure(any());
        verify(loginAttemptService, never()).recordSuccess(any());
    }

    @Test
    @WithMockUser(username = "alice", roles = "USER")
    void currentUserReturnsAuthenticatedUserProfile() throws Exception {
        when(userService.getByUsername("alice"))
                .thenReturn(new UserResponse(
                        2L,
                        "alice",
                        "Alice",
                        "alice@example.com",
                        false,
                        UserRole.USER,
                        true,
                        0,
                        false,
                        null,
                        false,
                        3L,
                        7L,
                        Map.of(ControllerModule.PERSON, AccessLevel.READ),
                        List.of(new UserFamilyMembershipSummary(11L, 3L, "Family A", FamilyRole.USER, 7L)),
                        Instant.parse("2026-01-01T00:00:00Z"),
                        Instant.parse("2026-01-01T00:00:00Z")));

        mockMvc.perform(get("/auth/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("alice"))
                .andExpect(jsonPath("$.personId").value(7))
                .andExpect(jsonPath("$.controllerAccess.PERSON").value("READ"))
                .andExpect(jsonPath("$.memberships[0].familyName").value("Family A"));
    }

    @Test
    void currentUserRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.title").value("Unauthorized"));
    }

    @Test
    @WithMockUser(username = "alice", roles = "USER")
    void authenticatedUserCanChangeOwnPassword() throws Exception {
        mockMvc.perform(post("/auth/change-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "currentPassword": "oldPassword123",
                                  "newPassword": "newPassword456"
                                }
                                """))
                .andExpect(status().isNoContent());

        verify(userService)
                .changeOwnPassword("alice", new ChangePasswordRequest("oldPassword123", "newPassword456"));
    }
}
