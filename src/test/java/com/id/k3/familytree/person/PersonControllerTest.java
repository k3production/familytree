package com.id.k3.familytree.person;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.id.k3.familytree.additionalfield.AdditionalFieldType;
import com.id.k3.familytree.approval.ChangeRequestStatus;
import com.id.k3.familytree.approval.ChangeRequestType;
import com.id.k3.familytree.approval.MutationOutcome;
import com.id.k3.familytree.approval.dto.ChangeRequestResponse;
import com.id.k3.familytree.common.DomainValidationException;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.config.SecurityConfig;
import com.id.k3.familytree.person.dto.CreatePersonRequest;
import com.id.k3.familytree.person.dto.PersonAdditionalFieldDto;
import com.id.k3.familytree.person.dto.PersonResponse;
import com.id.k3.familytree.person.dto.PersonSearchCriteria;
import com.id.k3.familytree.person.dto.UpdateOwnPrivacyRequest;
import com.id.k3.familytree.person.dto.UpdatePersonRequest;
import com.id.k3.familytree.security.AppJwtAuthenticationConverter;
import com.id.k3.familytree.security.ProblemDetailSecurityHandlers;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = PersonController.class)
@Import({SecurityConfig.class, ProblemDetailSecurityHandlers.class})
@WithMockUser(roles = "ADMIN")
class PersonControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PersonService personService;

    @MockitoBean
    private AppJwtAuthenticationConverter appJwtAuthenticationConverter;

    @Test
    void createReturns201WithLocationHeader() throws Exception {
        PersonResponse response = new PersonResponse(
                10L,
                "Ketut Pedungan Surata",
                "1944-01-16",
                null,
                "Denpasar",
                PersonSex.M,
                "Surata",
                "Jl. Merdeka 1",
                PiiVisibility.MASKED,
                List.of(new PersonAdditionalFieldDto(
                        "height_cm", "Height", AdditionalFieldType.NUMBER, new BigDecimal("170"))),
                List.of());
        when(personService.create(any(CreatePersonRequest.class))).thenReturn(response);

        mockMvc.perform(post("/persons")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Ketut Pedungan Surata",
                                  "dateOfBirth": "1944-01-16",
                                  "placeOfBirth": "Denpasar",
                                  "sex": "M",
                                  "alias": "Surata",
                                  "address": "Jl. Merdeka 1",
                                  "additionalFields": { "height_cm": "170" }
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/persons/10"))
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.fullName").value("Ketut Pedungan Surata"))
                .andExpect(jsonPath("$.additionalFields[0].value").value(170));
    }

    @Test
    void createReturnsProblemDetailWhenValidationFails() throws Exception {
        mockMvc.perform(post("/persons")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "",
                                  "dateOfBirth": "2999-01-01"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Error"))
                .andExpect(jsonPath("$.errors.fullName").exists())
                .andExpect(jsonPath("$.errors.dateOfBirth").exists());
    }

    @Test
    void createAcceptsOptionalBirthFieldsAndYearOnlyDateOfBirth() throws Exception {
        PersonResponse minimal = new PersonResponse(
                11L, "Minimal Person", null, null, null, null, null, null, PiiVisibility.MASKED, List.of(), List.of());
        when(personService.create(any(CreatePersonRequest.class))).thenReturn(minimal);

        mockMvc.perform(post("/persons")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Minimal Person"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dateOfBirth").doesNotExist())
                .andExpect(jsonPath("$.placeOfBirth").doesNotExist());

        PersonResponse yearOnly = new PersonResponse(
                12L, "Year Only", "1944", "1998", null, null, null, null, PiiVisibility.MASKED, List.of(), List.of());
        when(personService.create(any(CreatePersonRequest.class))).thenReturn(yearOnly);

        mockMvc.perform(post("/persons")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Year Only",
                                  "dateOfBirth": "1944",
                                  "dateOfDeath": "1998"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dateOfBirth").value("1944"))
                .andExpect(jsonPath("$.dateOfDeath").value("1998"));

        PersonResponse approxYear = new PersonResponse(
                13L, "Approx Year", "1944~", "1998~", null, null, null, null, PiiVisibility.MASKED, List.of(), List.of());
        when(personService.create(any(CreatePersonRequest.class))).thenReturn(approxYear);

        mockMvc.perform(post("/persons")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Approx Year",
                                  "dateOfBirth": "1944~",
                                  "dateOfDeath": "1998~"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dateOfBirth").value("1944~"))
                .andExpect(jsonPath("$.dateOfDeath").value("1998~"));

        mockMvc.perform(post("/persons")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Invalid Dates",
                                  "dateOfBirth": "1990-02-30",
                                  "dateOfDeath": "2999~"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.dateOfBirth").exists())
                .andExpect(jsonPath("$.errors.dateOfDeath").exists());
    }

    @Test
    void getByIdReturnsNotFoundProblemDetail() throws Exception {
        when(personService.getById(404L)).thenThrow(new ResourceNotFoundException("Person not found with id: 404"));

        mockMvc.perform(get("/persons/404"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource Not Found"))
                .andExpect(jsonPath("$.detail").value("Person not found with id: 404"));
    }

    @Test
    void searchBindsJsonCriteriaAndPageable() throws Exception {
        PersonResponse item = new PersonResponse(
                1L, "Putu Ady", "1975-10-06", null, "Denpasar", PersonSex.M, "Ady", null, PiiVisibility.MASKED, List.of(), List.of());
        when(personService.search(any(PersonSearchCriteria.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(item), PageRequest.of(0, 20), 1));

        mockMvc.perform(post("/persons/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Putu",
                                  "alias": "Ady"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[0].fullName").value("Putu Ady"))
                .andExpect(jsonPath("$.totalElements").value(1));

        verify(personService).search(eq(new PersonSearchCriteria("Putu", "Ady")), any(Pageable.class));
    }

    @Test
    void updateReturnsUpdatedPerson() throws Exception {
        PersonResponse updated = new PersonResponse(
                3L,
                "Made Diaz",
                "1983-05-28",
                null,
                "Gianyar",
                PersonSex.M,
                "Diaz",
                "Bali",
                PiiVisibility.MASKED,
                List.of(),
                List.of());
        when(personService.update(eq(3L), any(UpdatePersonRequest.class)))
                .thenReturn(MutationOutcome.applied(updated));

        mockMvc.perform(put("/persons/3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Made Diaz",
                                  "dateOfBirth": "1983-05-28",
                                  "placeOfBirth": "Gianyar",
                                  "sex": "M",
                                  "alias": "Diaz",
                                  "address": "Bali"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placeOfBirth").value("Gianyar"));
    }

    @Test
    void updateReturns202AcceptedWhenApprovalRequired() throws Exception {
        ChangeRequestResponse pending = new ChangeRequestResponse(
                42L, 1L, ChangeRequestType.PERSON_UPDATE, ChangeRequestStatus.PENDING,
                3L, null, 3L, null, null, 2L, "user1", null, null, null, java.time.Instant.now(), null);
        when(personService.update(eq(3L), any(UpdatePersonRequest.class)))
                .thenReturn(MutationOutcome.pending(pending));

        mockMvc.perform(put("/persons/3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Made Diaz"
                                }
                                """))
                .andExpect(status().isAccepted())
                .andExpect(header().string("Location", "http://localhost/change-requests/42"))
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void deleteReturns204AndMapsMissingTo404() throws Exception {
        when(personService.delete(5L)).thenReturn(MutationOutcome.appliedVoid());
        mockMvc.perform(delete("/persons/5")).andExpect(status().isNoContent());
        verify(personService).delete(5L);

        doThrow(new ResourceNotFoundException("Person not found with id: 99"))
                .when(personService)
                .delete(99L);

        mockMvc.perform(delete("/persons/99")).andExpect(status().isNotFound());
    }

    @Test
    @WithAnonymousUser
    void unauthenticatedRequestsReturn401() throws Exception {
        mockMvc.perform(post("/persons/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.title").value("Unauthorized"));
    }

    @Test
    @WithMockUser(authorities = {"ROLE_USER", "ACCESS_PERSON_READ"})
    void readOnlyUserCanReadPersonsButCannotWrite() throws Exception {
        when(personService.getById(1L))
                .thenReturn(new PersonResponse(
                        1L, "Putu", "1975", null, "Denpasar", PersonSex.M, null, null, PiiVisibility.MASKED, List.of(), List.of()));

        mockMvc.perform(get("/persons/1")).andExpect(status().isOk());

        mockMvc.perform(post("/persons")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "New Person",
                                  "dateOfBirth": "1990-01-01",
                                  "placeOfBirth": "Denpasar"
                                }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Forbidden"));
    }

    @Test
    @WithMockUser(authorities = {"ROLE_USER", "ACCESS_TREE_READ"})
    void userWithoutPersonAccessIsForbidden() throws Exception {
        mockMvc.perform(get("/persons/1"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Forbidden"));
    }

    @Test
    @WithMockUser(authorities = {"ROLE_USER", "ACCESS_PERSON_WRITE"})
    void updatePiiWithoutPiiWriteReturns403ProblemDetail() throws Exception {
        when(personService.update(eq(3L), any(UpdatePersonRequest.class)))
                .thenThrow(new AccessDeniedException(
                        "Updating person PII fields (dateOfBirth, address) requires ACCESS_PERSON_PII_WRITE authority"));

        mockMvc.perform(put("/persons/3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Made Diaz",
                                  "dateOfBirth": "1983-05-28",
                                  "placeOfBirth": "Gianyar",
                                  "address": "New Address"
                                }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Forbidden"));
    }

    @Test
    @WithMockUser(authorities = {"ROLE_USER", "ACCESS_PERSON_READ"})
    void searchWithDisallowedSortReturns400ProblemDetail() throws Exception {
        when(personService.search(any(PersonSearchCriteria.class), any(Pageable.class)))
                .thenThrow(new DomainValidationException("Sorting by field 'address' is not allowed"));

        mockMvc.perform(post("/persons/search")
                        .param("sort", "address,asc")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Error"));
    }

    @Test
    @WithMockUser(authorities = {"ROLE_USER"})
    void updateOwnPrivacyAllowsAuthenticatedUserWithoutPersonWriteAuthority() throws Exception {
        PersonResponse updated = new PersonResponse(
                4L,
                "Spouse User",
                "1990-05-10",
                null,
                "Denpasar",
                PersonSex.F,
                null,
                "Jl. Raya 1",
                PiiVisibility.UNMASKED_TO_PARENTS,
                List.of(),
                List.of());
        when(personService.updateOwnPrivacy(new UpdateOwnPrivacyRequest(PiiVisibility.UNMASKED_TO_PARENTS)))
                .thenReturn(updated);

        mockMvc.perform(patch("/persons/me/privacy")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "piiVisibility": "UNMASKED_TO_PARENTS"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.piiVisibility").value("UNMASKED_TO_PARENTS"));
    }
}
