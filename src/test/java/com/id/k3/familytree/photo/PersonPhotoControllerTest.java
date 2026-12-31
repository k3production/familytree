package com.id.k3.familytree.photo;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.id.k3.familytree.approval.MutationOutcome;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.config.SecurityConfig;
import com.id.k3.familytree.photo.dto.PersonPhotoResponse;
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
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = PersonPhotoController.class)
@Import({SecurityConfig.class, ProblemDetailSecurityHandlers.class})
@WithMockUser(roles = "ADMIN")
class PersonPhotoControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PersonPhotoService personPhotoService;

    @MockitoBean
    private AppJwtAuthenticationConverter appJwtAuthenticationConverter;

    @Test
    void uploadReturns201WithLocationHeader() throws Exception {
        PersonPhotoResponse response = new PersonPhotoResponse(
                5L,
                "/persons/1/photos/5",
                "image/jpeg",
                4L,
                "Portrait",
                true,
                Instant.parse("2026-01-01T00:00:00Z"));
        when(personPhotoService.upload(eq(1L), any(), eq("Portrait"), eq(true)))
                .thenReturn(MutationOutcome.applied(response));

        MockMultipartFile file =
                new MockMultipartFile("file", "portrait.jpg", MediaType.IMAGE_JPEG_VALUE, new byte[] {1, 2, 3, 4});

        mockMvc.perform(multipart("/persons/1/photos")
                        .file(file)
                        .param("caption", "Portrait")
                        .param("primary", "true"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/persons/1/photos/5"))
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.url").value("/persons/1/photos/5"))
                .andExpect(jsonPath("$.primary").value(true));
    }

    @Test
    void listReturnsPhotoMetadata() throws Exception {
        PersonPhotoResponse item = new PersonPhotoResponse(
                5L, "/persons/1/photos/5", "image/png", 120L, null, true, Instant.parse("2026-01-01T00:00:00Z"));
        when(personPhotoService.listByPerson(1L)).thenReturn(List.of(item));

        mockMvc.perform(get("/persons/1/photos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(5))
                .andExpect(jsonPath("$[0].contentType").value("image/png"));
    }

    @Test
    void downloadStreamsBytesWithContentTypeAndCacheHeaders() throws Exception {
        byte[] bytes = new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
        when(personPhotoService.loadContent(1L, 5L))
                .thenReturn(new PhotoContent(new ByteArrayResource(bytes), "image/jpeg", bytes.length, "\"5-100\""));

        mockMvc.perform(get("/persons/1/photos/5"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_JPEG))
                .andExpect(header().string("ETag", "\"5-100\""))
                .andExpect(header().string("Cache-Control", "no-store, private"))
                .andExpect(content().bytes(bytes));
    }

    @Test
    void setPrimaryAndDeleteDelegateToService() throws Exception {
        PersonPhotoResponse updated = new PersonPhotoResponse(
                6L, "/persons/1/photos/6", "image/jpeg", 10L, null, true, Instant.parse("2026-01-01T00:00:00Z"));
        when(personPhotoService.setPrimary(1L, 6L)).thenReturn(MutationOutcome.applied(updated));
        when(personPhotoService.delete(1L, 6L)).thenReturn(MutationOutcome.appliedVoid());

        mockMvc.perform(patch("/persons/1/photos/6/primary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.primary").value(true));

        mockMvc.perform(delete("/persons/1/photos/6")).andExpect(status().isNoContent());
        verify(personPhotoService).delete(1L, 6L);
    }

    @Test
    void downloadReturns404ProblemDetailWhenMissing() throws Exception {
        when(personPhotoService.loadContent(1L, 99L))
                .thenThrow(new ResourceNotFoundException("Photo not found with id: 99 for person: 1"));

        mockMvc.perform(get("/persons/1/photos/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource Not Found"));
    }

    @Test
    @WithAnonymousUser
    void unauthenticatedRequestsReturn401() throws Exception {
        mockMvc.perform(get("/persons/1/photos")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(authorities = {"ROLE_USER", "ACCESS_PHOTO_READ"})
    void readOnlyPhotoUserCanListButCannotDelete() throws Exception {
        when(personPhotoService.listByPerson(1L)).thenReturn(List.of());

        mockMvc.perform(get("/persons/1/photos")).andExpect(status().isOk());
        mockMvc.perform(delete("/persons/1/photos/5")).andExpect(status().isForbidden());
    }
}
