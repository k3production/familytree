package com.id.k3.familytree.family;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.id.k3.familytree.config.SecurityConfig;
import com.id.k3.familytree.family.dto.CreateFamilyRequest;
import com.id.k3.familytree.family.dto.FamilyResetResponse;
import com.id.k3.familytree.family.dto.FamilyResponse;
import com.id.k3.familytree.family.dto.UpdateFamilyRequest;
import com.id.k3.familytree.security.AppJwtAuthenticationConverter;
import com.id.k3.familytree.security.ProblemDetailSecurityHandlers;
import java.time.Instant;
import java.util.List;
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

@WebMvcTest(controllers = FamilyController.class)
@Import({SecurityConfig.class, ProblemDetailSecurityHandlers.class})
class FamilyControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FamilyService familyService;

    @MockitoBean
    private AppJwtAuthenticationConverter appJwtAuthenticationConverter;

    @Test
    @WithMockUser(roles = "ADMIN")
    void globalAdminCanPerformFullFamilyCrud() throws Exception {
        FamilyResponse response = new FamilyResponse(
                1L, "Surata Family", "Bali", Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-01-01T00:00:00Z"));
        when(familyService.create(any(CreateFamilyRequest.class))).thenReturn(response);
        when(familyService.list(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(response), PageRequest.of(0, 20), 1));
        when(familyService.getById(1L)).thenReturn(response);
        when(familyService.update(eq(1L), any(UpdateFamilyRequest.class))).thenReturn(response);

        mockMvc.perform(post("/families")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Surata Family", "description": "Bali"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/families/1"))
                .andExpect(jsonPath("$.name").value("Surata Family"));

        mockMvc.perform(get("/families"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(1));

        mockMvc.perform(get("/families/1")).andExpect(status().isOk());

        mockMvc.perform(put("/families/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Surata Family", "description": "Bali"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/families/1")).andExpect(status().isNoContent());
        verify(familyService).delete(1L);

        when(familyService.resetFamilyData(1L))
                .thenReturn(new FamilyResetResponse(1L, 10, 8, 4, 3, 2, 1, 5));
        mockMvc.perform(post("/families/1/reset"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.familyId").value(1))
                .andExpect(jsonPath("$.personsDeleted").value(10))
                .andExpect(jsonPath("$.membershipsUnlinked").value(5));
    }

    @Test
    @WithMockUser(roles = "FAMILY_ADMIN")
    void familyAdminCanViewAndUpdateOwnFamilyButCannotCreateOrDelete() throws Exception {
        FamilyResponse response = new FamilyResponse(
                1L, "Own Family", null, Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-01-01T00:00:00Z"));
        when(familyService.getById(1L)).thenReturn(response);
        when(familyService.update(eq(1L), any(UpdateFamilyRequest.class))).thenReturn(response);
        when(familyService.resetFamilyData(1L))
                .thenReturn(new FamilyResetResponse(1L, 3, 2, 1, 1, 0, 0, 1));

        mockMvc.perform(get("/families/1")).andExpect(status().isOk());
        mockMvc.perform(put("/families/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Own Family"}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(post("/families/1/reset"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.personsDeleted").value(3));

        mockMvc.perform(post("/families")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Another Family"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/families/1")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "USER")
    void regularUserIsForbiddenFromFamilyManagement() throws Exception {
        mockMvc.perform(get("/families")).andExpect(status().isForbidden());
        mockMvc.perform(post("/families/1/reset")).andExpect(status().isForbidden());
    }
}
