package com.id.k3.familytree.approval;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.id.k3.familytree.approval.dto.ChangeRequestResponse;
import com.id.k3.familytree.config.SecurityConfig;
import com.id.k3.familytree.photo.dto.PhotoContent;
import com.id.k3.familytree.security.AppJwtAuthenticationConverter;
import com.id.k3.familytree.security.ProblemDetailSecurityHandlers;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = ChangeRequestController.class)
@Import({SecurityConfig.class, ProblemDetailSecurityHandlers.class})
class ChangeRequestControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ChangeRequestService changeRequestService;

    @MockitoBean
    private AppJwtAuthenticationConverter appJwtAuthenticationConverter;

    @Test
    @WithMockUser(roles = "FAMILY_ADMIN")
    void familyAdminCanListApproveAndRejectChangeRequests() throws Exception {
        ChangeRequestResponse pending = sampleResponse(10L, ChangeRequestStatus.PENDING);
        ChangeRequestResponse approved = sampleResponse(10L, ChangeRequestStatus.APPROVED);
        ChangeRequestResponse rejected = sampleResponse(11L, ChangeRequestStatus.REJECTED);

        when(changeRequestService.list(eq(ChangeRequestStatus.PENDING), eq(null), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(pending), PageRequest.of(0, 20), 1));
        when(changeRequestService.approve(eq(10L), any())).thenReturn(approved);
        when(changeRequestService.reject(eq(11L), any())).thenReturn(rejected);

        mockMvc.perform(get("/change-requests").param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(10))
                .andExpect(jsonPath("$.content[0].status").value("PENDING"));

        mockMvc.perform(post("/change-requests/10/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "comment": "Verified" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        mockMvc.perform(post("/change-requests/11/reject"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
    }

    @Test
    @WithMockUser(roles = "USER")
    void regularUserCanViewAndCancelOwnRequestButCannotApproveOrReject() throws Exception {
        when(changeRequestService.getById(10L)).thenReturn(sampleResponse(10L, ChangeRequestStatus.PENDING));
        when(changeRequestService.cancel(10L)).thenReturn(sampleResponse(10L, ChangeRequestStatus.CANCELLED));

        mockMvc.perform(get("/change-requests/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10));

        mockMvc.perform(post("/change-requests/10/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(post("/change-requests/10/approve"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Forbidden"));

        mockMvc.perform(post("/change-requests/10/reject"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Forbidden"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void downloadStagedPhotoStreamsWithCacheHeaders() throws Exception {
        byte[] bytes = new byte[] {1, 2, 3};
        when(changeRequestService.loadStagedPhoto(15L))
                .thenReturn(new PhotoContent(new ByteArrayResource(bytes), "image/jpeg", 3L, "\"cr-15-100\""));

        mockMvc.perform(get("/change-requests/15/staged-photo"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_JPEG))
                .andExpect(header().string("Cache-Control", "no-store, private"))
                .andExpect(header().string("ETag", "\"cr-15-100\""))
                .andExpect(content().bytes(bytes));
    }

    @Test
    @WithAnonymousUser
    void unauthenticatedRequestsReturn401() throws Exception {
        mockMvc.perform(get("/change-requests")).andExpect(status().isUnauthorized());
    }

    private ChangeRequestResponse sampleResponse(Long id, ChangeRequestStatus status) {
        return new ChangeRequestResponse(
                id,
                1L,
                ChangeRequestType.PERSON_UPDATE,
                status,
                5L,
                null,
                5L,
                null,
                null,
                2L,
                "user1",
                status == ChangeRequestStatus.PENDING ? null : 1L,
                status == ChangeRequestStatus.PENDING ? null : "admin",
                null,
                Instant.parse("2026-01-01T00:00:00Z"),
                status == ChangeRequestStatus.PENDING ? null : Instant.parse("2026-01-02T00:00:00Z"));
    }
}
