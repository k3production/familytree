package com.id.k3.familytree.relationship;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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

import com.id.k3.familytree.common.DomainValidationException;
import com.id.k3.familytree.person.PersonSex;
import com.id.k3.familytree.relationship.dto.CreateParentChildRequest;
import com.id.k3.familytree.relationship.dto.CreatePartnershipRequest;
import com.id.k3.familytree.relationship.dto.FamilyTreeResponse;
import com.id.k3.familytree.relationship.dto.ParentChildEdgeDto;
import com.id.k3.familytree.relationship.dto.ParentChildResponse;
import com.id.k3.familytree.relationship.dto.PartnershipEdgeDto;
import com.id.k3.familytree.relationship.dto.PartnershipResponse;
import com.id.k3.familytree.relationship.dto.PersonTreeNodeDto;
import com.id.k3.familytree.relationship.dto.UpdatePartnershipRequest;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {RelationshipController.class, TreeController.class})
class RelationshipControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RelationshipService relationshipService;

    @MockitoBean
    private TreeService treeService;

    @Test
    void parentChildCrudEndpointsWork() throws Exception {
        when(relationshipService.createParentChild(any(CreateParentChildRequest.class)))
                .thenReturn(new ParentChildResponse(10L, 1L, 2L));
        when(relationshipService.getParents(2L)).thenReturn(List.of(new ParentChildResponse(10L, 1L, 2L)));

        mockMvc.perform(post("/relationships/parent-child")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "parentId": 1,
                                  "childId": 2
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/relationships/parent-child/10"))
                .andExpect(jsonPath("$.parentId").value(1))
                .andExpect(jsonPath("$.childId").value(2));

        mockMvc.perform(get("/persons/2/parents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].parentId").value(1));

        mockMvc.perform(delete("/relationships/parent-child/10")).andExpect(status().isNoContent());
        verify(relationshipService).deleteParentChild(10L);
    }

    @Test
    void partnershipEndpointsSupportCreatePutPatchAndDelete() throws Exception {
        PartnershipResponse created = new PartnershipResponse(
                20L, 1L, 2L, PartnershipStatus.SPOUSE, LocalDate.of(2015, 6, 1), null);
        PartnershipResponse updated = new PartnershipResponse(
                20L, 1L, 2L, PartnershipStatus.EX_SPOUSE, LocalDate.of(2015, 6, 1), LocalDate.of(2023, 1, 1));

        when(relationshipService.createPartnership(any(CreatePartnershipRequest.class))).thenReturn(created);
        when(relationshipService.updatePartnership(eq(20L), any(UpdatePartnershipRequest.class)))
                .thenReturn(updated);

        mockMvc.perform(post("/relationships/partnerships")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "personAId": 1,
                                  "personBId": 2,
                                  "status": "SPOUSE",
                                  "startDate": "2015-06-01"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/relationships/partnerships/20"))
                .andExpect(jsonPath("$.status").value("SPOUSE"));

        mockMvc.perform(patch("/relationships/partnerships/20")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "status": "EX_SPOUSE",
                                  "startDate": "2015-06-01",
                                  "endDate": "2023-01-01"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EX_SPOUSE"));

        mockMvc.perform(put("/relationships/partnerships/20")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "status": "EX_SPOUSE",
                                  "startDate": "2015-06-01",
                                  "endDate": "2023-01-01"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.endDate").value("2023-01-01"));

        mockMvc.perform(delete("/relationships/partnerships/20")).andExpect(status().isNoContent());
        verify(relationshipService).deletePartnership(20L);
    }

    @Test
    void treeEndpointReturnsFlatGraphDtoAndMapsValidationError() throws Exception {
        FamilyTreeResponse tree = new FamilyTreeResponse(
                2L,
                1,
                1,
                List.of(
                        new PersonTreeNodeDto(
                                1L, "Parent", LocalDate.of(1950, 1, 1), "Denpasar", PersonSex.M, null, -1),
                        new PersonTreeNodeDto(
                                2L, "Root", LocalDate.of(1980, 1, 1), "Denpasar", PersonSex.M, null, 0)),
                List.of(new ParentChildEdgeDto(10L, 1L, 2L)),
                List.of(new PartnershipEdgeDto(20L, 2L, 3L, PartnershipStatus.SPOUSE, null, null)));

        when(treeService.getFamilyTree(2L, 1, 1)).thenReturn(tree);
        when(treeService.getFamilyTree(2L, 99, null))
                .thenThrow(new DomainValidationException("upDepth must be between 0 and 10"));

        mockMvc.perform(get("/persons/2/tree").param("upDepth", "1").param("downDepth", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rootPersonId").value(2))
                .andExpect(jsonPath("$.nodes.length()").value(2))
                .andExpect(jsonPath("$.parentChildEdges[0].parentId").value(1))
                .andExpect(jsonPath("$.partnershipEdges[0].status").value("SPOUSE"));

        mockMvc.perform(get("/persons/2/tree").param("upDepth", "99"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Error"));
    }
}
