package com.id.k3.familytree.person;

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

import com.id.k3.familytree.additionalfield.AdditionalFieldType;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.person.dto.CreatePersonRequest;
import com.id.k3.familytree.person.dto.PersonAdditionalFieldDto;
import com.id.k3.familytree.person.dto.PersonResponse;
import com.id.k3.familytree.person.dto.PersonSearchCriteria;
import com.id.k3.familytree.person.dto.UpdatePersonRequest;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = PersonController.class)
class PersonControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PersonService personService;

    @Test
    void createReturns201WithLocationHeader() throws Exception {
        PersonResponse response = new PersonResponse(
                10L,
                "Ketut Pedungan Surata",
                LocalDate.of(1944, 1, 16),
                "Denpasar",
                PersonSex.M,
                "Surata",
                "Jl. Merdeka 1",
                List.of(new PersonAdditionalFieldDto(
                        "height_cm", "Height", AdditionalFieldType.NUMBER, new BigDecimal("170"))));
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
                                  "dateOfBirth": "2999-01-01",
                                  "placeOfBirth": ""
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Error"))
                .andExpect(jsonPath("$.errors.fullName").exists())
                .andExpect(jsonPath("$.errors.dateOfBirth").exists())
                .andExpect(jsonPath("$.errors.placeOfBirth").exists());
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
    void searchBindsQueryCriteriaAndPageable() throws Exception {
        PersonResponse item = new PersonResponse(
                1L, "Putu Ady", LocalDate.of(1975, 10, 6), "Denpasar", PersonSex.M, "Ady", null, List.of());
        when(personService.search(any(PersonSearchCriteria.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(item), PageRequest.of(0, 20), 1));

        mockMvc.perform(get("/persons")
                        .param("fullName", "Putu")
                        .param("sex", "M")
                        .param("bornFrom", "1970-01-01")
                        .param("bornTo", "1980-12-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[0].fullName").value("Putu Ady"))
                .andExpect(jsonPath("$.totalElements").value(1));

        verify(personService)
                .search(
                        eq(new PersonSearchCriteria(
                                "Putu",
                                null,
                                null,
                                null,
                                PersonSex.M,
                                null,
                                LocalDate.of(1970, 1, 1),
                                LocalDate.of(1980, 12, 31),
                                null,
                                null)),
                        any(Pageable.class));
    }

    @Test
    void updateReturnsUpdatedPerson() throws Exception {
        PersonResponse updated = new PersonResponse(
                3L, "Made Diaz", LocalDate.of(1983, 5, 28), "Gianyar", PersonSex.M, "Diaz", "Bali", List.of());
        when(personService.update(eq(3L), any(UpdatePersonRequest.class))).thenReturn(updated);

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
    void deleteReturns204AndMapsMissingTo404() throws Exception {
        mockMvc.perform(delete("/persons/5")).andExpect(status().isNoContent());
        verify(personService).delete(5L);

        doThrow(new ResourceNotFoundException("Person not found with id: 99"))
                .when(personService)
                .delete(99L);

        mockMvc.perform(delete("/persons/99")).andExpect(status().isNotFound());
    }
}
