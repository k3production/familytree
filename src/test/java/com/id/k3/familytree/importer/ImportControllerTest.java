package com.id.k3.familytree.importer;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.id.k3.familytree.config.SecurityConfig;
import com.id.k3.familytree.importer.dto.ImportResultResponse;
import com.id.k3.familytree.security.AppJwtAuthenticationConverter;
import com.id.k3.familytree.security.ProblemDetailSecurityHandlers;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = ImportController.class)
@Import({SecurityConfig.class, ProblemDetailSecurityHandlers.class})
class ImportControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FamTreeImportService famTreeImportService;

    @MockitoBean
    private AppJwtAuthenticationConverter appJwtAuthenticationConverter;

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanImportFamTreeFiles() throws Exception {
        when(famTreeImportService.importData(any(), any(), any(), eq(false)))
                .thenReturn(new ImportResultResponse(ImportSource.FAMTREE, 10, 8, 4, 5, 22, List.of("sample warning")));

        mockMvc.perform(multipart("/imports/famtree")
                        .file(new MockMultipartFile("namFile", "a.nam", "text/plain", "A|1||\n".getBytes(StandardCharsets.UTF_8)))
                        .file(new MockMultipartFile("genFile", "a.gen", "text/plain", "1||||||\n".getBytes(StandardCharsets.UTF_8)))
                        .file(new MockMultipartFile("datFile", "a.dat", "text/plain", "F1\n".getBytes(StandardCharsets.UTF_8))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("FAMTREE"))
                .andExpect(jsonPath("$.personsImported").value(10))
                .andExpect(jsonPath("$.parentChildRelationshipsImported").value(8))
                .andExpect(jsonPath("$.partnershipsImported").value(4))
                .andExpect(jsonPath("$.additionalFieldDefinitionsCreated").value(5))
                .andExpect(jsonPath("$.additionalFieldValuesImported").value(22))
                .andExpect(jsonPath("$.warnings[0]").value("sample warning"));
    }

    @Test
    @WithMockUser(roles = "FAMILY_ADMIN")
    void familyAdminCanPassResetBeforeImportFlag() throws Exception {
        when(famTreeImportService.importData(any(), any(), any(), eq(true)))
                .thenReturn(new ImportResultResponse(ImportSource.FAMTREE, 2, 1, 0, 1, 2, List.of()));

        mockMvc.perform(multipart("/imports/famtree")
                        .file(new MockMultipartFile("namFile", "a.nam", "text/plain", "A|1||\n".getBytes(StandardCharsets.UTF_8)))
                        .file(new MockMultipartFile("genFile", "a.gen", "text/plain", "1||||||\n".getBytes(StandardCharsets.UTF_8)))
                        .file(new MockMultipartFile("datFile", "a.dat", "text/plain", "F1\n".getBytes(StandardCharsets.UTF_8)))
                        .param("resetBeforeImport", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.personsImported").value(2));

        verify(famTreeImportService).importData(any(), any(), any(), eq(true));
    }

    @Test
    @WithMockUser(roles = "USER")
    void nonAdminGets403() throws Exception {
        mockMvc.perform(multipart("/imports/famtree")
                        .file(new MockMultipartFile("namFile", "a.nam", "text/plain", "A|1||\n".getBytes(StandardCharsets.UTF_8)))
                        .file(new MockMultipartFile("genFile", "a.gen", "text/plain", "1||||||\n".getBytes(StandardCharsets.UTF_8)))
                        .file(new MockMultipartFile("datFile", "a.dat", "text/plain", "F1\n".getBytes(StandardCharsets.UTF_8))))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithAnonymousUser
    void anonymousGets401() throws Exception {
        mockMvc.perform(multipart("/imports/famtree")
                        .file(new MockMultipartFile("namFile", "a.nam", "text/plain", "A|1||\n".getBytes(StandardCharsets.UTF_8)))
                        .file(new MockMultipartFile("genFile", "a.gen", "text/plain", "1||||||\n".getBytes(StandardCharsets.UTF_8)))
                        .file(new MockMultipartFile("datFile", "a.dat", "text/plain", "F1\n".getBytes(StandardCharsets.UTF_8))))
                .andExpect(status().isUnauthorized());
    }
}
