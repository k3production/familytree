package com.id.k3.familytree.user;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.id.k3.familytree.config.SecurityConfig;
import com.id.k3.familytree.security.AppJwtAuthenticationConverter;
import com.id.k3.familytree.security.ProblemDetailSecurityHandlers;
import com.id.k3.familytree.user.dto.CreateFamilyMembershipRequest;
import com.id.k3.familytree.user.dto.FamilyMembershipResponse;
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

@WebMvcTest(controllers = FamilyMembershipController.class)
@Import({SecurityConfig.class, ProblemDetailSecurityHandlers.class})
class FamilyMembershipControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FamilyMembershipService membershipService;

    @MockitoBean
    private AppJwtAuthenticationConverter appJwtAuthenticationConverter;

    @Test
    @WithMockUser(roles = "ADMIN")
    void globalAdminCanLinkExistingUserAndListAndDeleteMemberships() throws Exception {
        FamilyMembershipResponse response = new FamilyMembershipResponse(
                12L,
                10L,
                "alice",
                "Alice",
                2L,
                "Family B",
                FamilyRole.USER,
                50L,
                Map.of(ControllerModule.PERSON, AccessLevel.READ),
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-01T00:00:00Z"));
        when(membershipService.create(eq(2L), any(CreateFamilyMembershipRequest.class))).thenReturn(response);
        when(membershipService.listByFamily(eq(2L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(response), PageRequest.of(0, 20), 1));

        mockMvc.perform(post("/families/2/memberships")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "alice",
                                  "role": "USER",
                                  "personId": 50,
                                  "controllerAccess": { "PERSON": "READ" }
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/families/2/memberships/12"))
                .andExpect(jsonPath("$.username").value("alice"));

        mockMvc.perform(get("/families/2/memberships"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].familyName").value("Family B"));

        mockMvc.perform(delete("/families/2/memberships/12")).andExpect(status().isNoContent());
        verify(membershipService).delete(2L, 12L);
    }

    @Test
    @WithMockUser(roles = "FAMILY_ADMIN")
    void familyAdminCannotLinkExistingUsersAcrossFamiliesButCanListAndRemoveOwn() throws Exception {
        when(membershipService.listByFamily(eq(2L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        mockMvc.perform(post("/families/2/memberships")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username": "alice", "role": "USER"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/families/2/memberships")).andExpect(status().isOk());
        mockMvc.perform(delete("/families/2/memberships/12")).andExpect(status().isNoContent());
    }
}
