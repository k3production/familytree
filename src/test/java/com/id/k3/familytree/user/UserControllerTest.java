package com.id.k3.familytree.user;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.id.k3.familytree.config.SecurityConfig;
import com.id.k3.familytree.security.AppJwtAuthenticationConverter;
import com.id.k3.familytree.security.ProblemDetailSecurityHandlers;
import com.id.k3.familytree.user.dto.CreateUserRequest;
import com.id.k3.familytree.user.dto.UpdateControllerAccessRequest;
import com.id.k3.familytree.user.dto.UserResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = UserController.class)
@Import({SecurityConfig.class, ProblemDetailSecurityHandlers.class})
class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private AppJwtAuthenticationConverter appJwtAuthenticationConverter;

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanCreateListUpdateAccessAndDeleteUsers() throws Exception {
        UserResponse created = new UserResponse(
                10L,
                "editor",
                "Family Editor",
                "editor@example.com",
                false,
                UserRole.USER,
                true,
                0,
                false,
                null,
                true,
                1L,
                5L,
                Map.of(ControllerModule.PERSON, AccessLevel.READ),
                List.of(),
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-01T00:00:00Z"));

        when(userService.create(any(CreateUserRequest.class))).thenReturn(created);
        when(userService.list(isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(created), PageRequest.of(0, 20), 1));
        when(userService.updateControllerAccess(eq(10L), any(UpdateControllerAccessRequest.class)))
                .thenReturn(new UserResponse(
                        10L,
                        "editor",
                        "Family Editor",
                        "editor@example.com",
                        false,
                        UserRole.USER,
                        true,
                        0,
                        false,
                        null,
                        true,
                        1L,
                        5L,
                        Map.of(ControllerModule.PERSON, AccessLevel.READ_WRITE),
                        List.of(),
                        Instant.parse("2026-01-01T00:00:00Z"),
                        Instant.parse("2026-01-02T00:00:00Z")));

        mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "editor",
                                  "password": "password123",
                                  "fullName": "Family Editor",
                                  "email": "editor@example.com",
                                  "role": "USER",
                                  "personId": 5,
                                  "controllerAccess": {
                                    "PERSON": "READ"
                                  }
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/users/10"))
                .andExpect(jsonPath("$.username").value("editor"))
                .andExpect(jsonPath("$.personId").value(5))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.controllerAccess.PERSON").value("READ"));

        mockMvc.perform(get("/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].username").value("editor"));

        mockMvc.perform(patch("/users/10/controller-access")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "controllerAccess": {
                                    "PERSON": "READ_WRITE"
                                  }
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.controllerAccess.PERSON").value("READ_WRITE"));

        mockMvc.perform(delete("/users/10")).andExpect(status().isNoContent());
        verify(userService).delete(10L);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanUnlockLockedUser() throws Exception {
        when(userService.unlock(10L))
                .thenReturn(new UserResponse(
                        10L,
                        "editor",
                        "Family Editor",
                        "editor@example.com",
                        false,
                        UserRole.USER,
                        true,
                        0,
                        false,
                        null,
                        true,
                        1L,
                        5L,
                        Map.of(ControllerModule.PERSON, AccessLevel.READ),
                        List.of(),
                        Instant.parse("2026-01-01T00:00:00Z"),
                        Instant.parse("2026-01-02T00:00:00Z")));

        mockMvc.perform(post("/users/10/unlock"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("editor"))
                .andExpect(jsonPath("$.failedLoginAttempts").value(0))
                .andExpect(jsonPath("$.locked").value(false));
        verify(userService).unlock(10L);
    }

    @Test
    @WithMockUser(authorities = {"ROLE_USER", "ACCESS_PERSON_WRITE"})
    void nonAdminUserIsForbiddenFromUserManagement() throws Exception {
        mockMvc.perform(get("/users"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Forbidden"));
    }

    @Test
    void unauthenticatedRequestReturns401ProblemDetail() throws Exception {
        mockMvc.perform(get("/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.title").value("Unauthorized"));
    }
}
