package com.id.k3.familytree.additionalfield;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.id.k3.familytree.additionalfield.dto.AdditionalFieldResponse;
import com.id.k3.familytree.additionalfield.dto.CreateAdditionalFieldRequest;
import com.id.k3.familytree.additionalfield.dto.UpdateAdditionalFieldRequest;
import com.id.k3.familytree.common.ResourceConflictException;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.config.SecurityConfig;
import com.id.k3.familytree.security.AppJwtAuthenticationConverter;
import com.id.k3.familytree.security.ProblemDetailSecurityHandlers;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = AdditionalFieldController.class)
@Import({SecurityConfig.class, ProblemDetailSecurityHandlers.class})
@WithMockUser(roles = "ADMIN")
class AdditionalFieldControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdditionalFieldService additionalFieldService;

    @MockitoBean
    private AppJwtAuthenticationConverter appJwtAuthenticationConverter;

    @Test
    void createReturns201WithLocationHeader() throws Exception {
        AdditionalFieldResponse response = new AdditionalFieldResponse(
                1L, "occupation", "Occupation", AdditionalFieldType.STRING, true, AdditionalFieldScope.FAMILY, 1L);
        when(additionalFieldService.create(any(CreateAdditionalFieldRequest.class))).thenReturn(response);

        mockMvc.perform(post("/additional-fields")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "occupation",
                                  "displayName": "Occupation",
                                  "fieldType": "STRING"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/additional-fields/1"))
                .andExpect(jsonPath("$.name").value("occupation"))
                .andExpect(jsonPath("$.fieldType").value("STRING"));
    }

    @Test
    void createReturns400ForInvalidKeyPatternAnd409ForConflict() throws Exception {
        mockMvc.perform(post("/additional-fields")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Invalid Name!",
                                  "displayName": "",
                                  "fieldType": "STRING"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Error"))
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.displayName").exists());

        when(additionalFieldService.create(any(CreateAdditionalFieldRequest.class)))
                .thenThrow(new ResourceConflictException("Additional field already exists with name: occupation"));

        mockMvc.perform(post("/additional-fields")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "occupation",
                                  "displayName": "Occupation",
                                  "fieldType": "STRING"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Resource Conflict"));
    }

    @Test
    void listAndGetByIdReturnExpectedPayloads() throws Exception {
        AdditionalFieldResponse item = new AdditionalFieldResponse(
                2L, "height_cm", "Height (cm)", AdditionalFieldType.NUMBER, true, AdditionalFieldScope.GLOBAL, null);
        when(additionalFieldService.listAll()).thenReturn(List.of(item));
        when(additionalFieldService.getById(2L)).thenReturn(item);
        when(additionalFieldService.getById(99L))
                .thenThrow(new ResourceNotFoundException("Additional field not found with id: 99"));

        mockMvc.perform(get("/additional-fields"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("height_cm"));

        mockMvc.perform(get("/additional-fields/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Height (cm)"));

        mockMvc.perform(get("/additional-fields/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource Not Found"));
    }

    @Test
    void updateAndDeleteHandleSuccessAndNotFound() throws Exception {
        AdditionalFieldResponse updated = new AdditionalFieldResponse(
                2L, "height_cm", "Stature (cm)", AdditionalFieldType.NUMBER, true, AdditionalFieldScope.GLOBAL, null);
        when(additionalFieldService.update(eq(2L), any(UpdateAdditionalFieldRequest.class))).thenReturn(updated);

        mockMvc.perform(put("/additional-fields/2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "displayName": "Stature (cm)"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Stature (cm)"));

        mockMvc.perform(delete("/additional-fields/2")).andExpect(status().isNoContent());
        verify(additionalFieldService).delete(2L);

        doThrow(new ResourceNotFoundException("Additional field not found with id: 99"))
                .when(additionalFieldService)
                .delete(99L);

        mockMvc.perform(delete("/additional-fields/99")).andExpect(status().isNotFound());
    }

    @Test
    @WithAnonymousUser
    void unauthenticatedRequestsReturn401() throws Exception {
        mockMvc.perform(get("/additional-fields")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(authorities = {"ROLE_USER", "ACCESS_ADDITIONAL_FIELD_READ"})
    void readOnlyUserCanListButCannotCreate() throws Exception {
        when(additionalFieldService.listAll()).thenReturn(List.of());

        mockMvc.perform(get("/additional-fields")).andExpect(status().isOk());
        mockMvc.perform(post("/additional-fields")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "occupation",
                                  "displayName": "Occupation",
                                  "fieldType": "STRING"
                                }
                                """))
                .andExpect(status().isForbidden());
    }
}
