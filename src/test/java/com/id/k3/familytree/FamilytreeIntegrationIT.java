package com.id.k3.familytree;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.id.k3.familytree.additionalfield.AdditionalFieldDefinitionRepository;
import com.id.k3.familytree.person.PersonAdditionalFieldValueRepository;
import com.id.k3.familytree.person.PersonRepository;
import com.id.k3.familytree.relationship.ParentChildRelationshipRepository;
import com.id.k3.familytree.relationship.PartnershipRelationshipRepository;
import com.id.k3.familytree.user.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("postgres")
@Testcontainers(disabledWithoutDocker = true)
class FamilytreeIntegrationIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PartnershipRelationshipRepository partnershipRepository;

    @Autowired
    private ParentChildRelationshipRepository parentChildRepository;

    @Autowired
    private PersonAdditionalFieldValueRepository additionalFieldValueRepository;

    @Autowired
    private PersonRepository personRepository;

    @Autowired
    private AdditionalFieldDefinitionRepository additionalFieldDefinitionRepository;

    @Autowired
    private AppUserRepository userRepository;

    private String adminBearerToken;

    @BeforeEach
    void cleanDatabase() throws Exception {
        partnershipRepository.deleteAll();
        parentChildRepository.deleteAll();
        additionalFieldValueRepository.deleteAll();
        personRepository.deleteAll();
        additionalFieldDefinitionRepository.deleteAll();
        userRepository.findAll().stream()
                .filter(user -> !"admin".equals(user.getUsername()))
                .forEach(userRepository::delete);
        adminBearerToken = "Bearer " + loginAndGetToken("admin", "admin123");
    }

    @Test
    void additionalFieldsAndPersonCrudAndSearchEndToEnd() throws Exception {
        mockMvc.perform(post("/additional-fields")
                        .header(HttpHeaders.AUTHORIZATION, adminBearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "occupation",
                                  "displayName": "Occupation",
                                  "fieldType": "STRING"
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/additional-fields")
                        .header(HttpHeaders.AUTHORIZATION, adminBearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "occupation",
                                  "displayName": "Duplicate",
                                  "fieldType": "STRING"
                                }
                                """))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/additional-fields")
                        .header(HttpHeaders.AUTHORIZATION, adminBearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "height_cm",
                                  "displayName": "Height (cm)",
                                  "fieldType": "NUMBER"
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/additional-fields")
                        .header(HttpHeaders.AUTHORIZATION, adminBearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "graduation_date",
                                  "displayName": "Graduation Date",
                                  "fieldType": "DATE"
                                }
                                """))
                .andExpect(status().isCreated());

        long personId = createPerson(
                "Made Diaz Dwiastamika",
                "1983-05-28",
                "Denpasar",
                "M",
                "Diaz",
                "Jl. Merdeka 10",
                """
                {"occupation": "Architect", "height_cm": "172.5", "graduation_date": "2005-08-17"}
                """);

        mockMvc.perform(get("/persons/{id}", personId).header(HttpHeaders.AUTHORIZATION, adminBearerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Made Diaz Dwiastamika"))
                .andExpect(jsonPath("$.additionalFields.length()").value(3))
                .andExpect(jsonPath("$.additionalFields[0].name").value("graduation_date"))
                .andExpect(jsonPath("$.additionalFields[0].value").value("2005-08-17"))
                .andExpect(jsonPath("$.additionalFields[1].name").value("height_cm"))
                .andExpect(jsonPath("$.additionalFields[1].value").value(172.5))
                .andExpect(jsonPath("$.additionalFields[2].name").value("occupation"))
                .andExpect(jsonPath("$.additionalFields[2].value").value("Architect"));

        mockMvc.perform(put("/persons/{id}", personId)
                        .header(HttpHeaders.AUTHORIZATION, adminBearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Made Diaz Dwiastamika",
                                  "dateOfBirth": "1983-05-28",
                                  "placeOfBirth": "Gianyar",
                                  "sex": "M",
                                  "alias": "Diaz",
                                  "address": "Bali",
                                  "additionalFields": {
                                    "occupation": "Principal Architect"
                                  }
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placeOfBirth").value("Gianyar"))
                .andExpect(jsonPath("$.additionalFields.length()").value(1))
                .andExpect(jsonPath("$.additionalFields[0].value").value("Principal Architect"));

        mockMvc.perform(post("/persons/search")
                        .header(HttpHeaders.AUTHORIZATION, adminBearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "diaz",
                                  "alias": "diaz"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(personId));
    }

    @Test
    void relationshipsAndMultiGenerationFlatGraphTreeEndToEnd() throws Exception {
        long grandparent = createPerson("Grandparent", "1944-01-16", "Denpasar", "M", null, null, null);
        long parent1 = createPerson("Parent One", "1970-01-01", "Denpasar", "M", null, null, null);
        long parent2 = createPerson("Parent Two", "1972-02-02", "Denpasar", "F", null, null, null);
        long adoptiveParent = createPerson("Adoptive Parent", "1971-03-03", "Ubud", "F", null, null, null);
        long root = createPerson("Root Person", "1995-05-28", "Denpasar", "M", null, null, null);
        long exSpouse = createPerson("Ex Spouse", "1996-06-07", "Denpasar", "F", null, null, null);
        long spouse = createPerson("Current Spouse", "1997-07-08", "Denpasar", "F", null, null, null);
        long child = createPerson("Child Person", "2018-03-21", "Denpasar", "F", null, null, null);

        createParentChild(grandparent, parent1);
        createParentChild(parent1, root);
        createParentChild(parent2, root);
        createParentChild(adoptiveParent, root);
        createParentChild(root, child);
        createParentChild(exSpouse, child);

        mockMvc.perform(get("/persons/{id}/parents", root).header(HttpHeaders.AUTHORIZATION, adminBearerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));

        mockMvc.perform(post("/relationships/parent-child")
                        .header(HttpHeaders.AUTHORIZATION, adminBearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"parentId": %d, "childId": %d}
                                """.formatted(child, grandparent)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Error"));

        long exPartnershipId = createPartnership(root, exSpouse, "SPOUSE", "2016-01-01");
        mockMvc.perform(patch("/relationships/partnerships/{id}", exPartnershipId)
                        .header(HttpHeaders.AUTHORIZATION, adminBearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "status": "EX_SPOUSE",
                                  "startDate": "2016-01-01",
                                  "endDate": "2020-01-01"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EX_SPOUSE"));

        createPartnership(root, spouse, "SPOUSE", "2022-05-01");

        MvcResult treeResult = mockMvc.perform(get("/persons/{id}/tree", root)
                        .header(HttpHeaders.AUTHORIZATION, adminBearerToken)
                        .param("upDepth", "2")
                        .param("downDepth", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rootPersonId").value(root))
                .andExpect(jsonPath("$.nodes.length()").value(8))
                .andExpect(jsonPath("$.parentChildEdges.length()").value(6))
                .andExpect(jsonPath("$.partnershipEdges.length()").value(2))
                .andReturn();

        JsonNode treeJson = objectMapper.readTree(treeResult.getResponse().getContentAsString());
        assertThat(treeJson.get("nodes").get(0).get("generationOffset").asInt()).isEqualTo(-2);
        assertThat(treeJson.get("nodes").get(0).get("id").asLong()).isEqualTo(grandparent);

        mockMvc.perform(delete("/persons/{id}", grandparent).header(HttpHeaders.AUTHORIZATION, adminBearerToken))
                .andExpect(status().isNoContent());
        assertThat(personRepository.existsById(grandparent)).isFalse();
    }

    @Test
    void jwtAuthenticationAndPerUserReadWriteControllerAccessEndToEnd() throws Exception {
        mockMvc.perform(post("/persons/search").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());

        MvcResult createdUserResult = mockMvc.perform(post("/users")
                        .header(HttpHeaders.AUTHORIZATION, adminBearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "family_member",
                                  "password": "memberPassword123",
                                  "fullName": "Family Member",
                                  "email": "member@familytree.local",
                                  "role": "USER",
                                  "controllerAccess": {
                                    "PERSON": "READ",
                                    "TREE": "READ"
                                  }
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        long userId = objectMapper
                .readTree(createdUserResult.getResponse().getContentAsString())
                .get("id")
                .asLong();

        String userBearer = "Bearer " + loginAndGetToken("family_member", "memberPassword123");

        mockMvc.perform(get("/auth/me").header(HttpHeaders.AUTHORIZATION, userBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("family_member"));

        mockMvc.perform(post("/persons/search")
                        .header(HttpHeaders.AUTHORIZATION, userBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/persons")
                        .header(HttpHeaders.AUTHORIZATION, userBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Blocked Create",
                                  "dateOfBirth": "1990-01-01",
                                  "placeOfBirth": "Denpasar"
                                }
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/additional-fields").header(HttpHeaders.AUTHORIZATION, userBearer))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/users").header(HttpHeaders.AUTHORIZATION, userBearer))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/users/{id}/controller-access", userId)
                        .header(HttpHeaders.AUTHORIZATION, adminBearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "controllerAccess": {
                                    "PERSON": "READ_WRITE",
                                    "TREE": "READ"
                                  }
                                }
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/persons")
                        .header(HttpHeaders.AUTHORIZATION, userBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Allowed Create",
                                  "dateOfBirth": "1990-01-01",
                                  "placeOfBirth": "Denpasar"
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(put("/users/{id}", userId)
                        .header(HttpHeaders.AUTHORIZATION, adminBearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Family Member",
                                  "email": "member@familytree.local",
                                  "role": "USER",
                                  "enabled": false,
                                  "controllerAccess": {
                                    "PERSON": "READ_WRITE"
                                  }
                                }
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/persons/search")
                        .header(HttpHeaders.AUTHORIZATION, userBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    private String loginAndGetToken(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "%s",
                                  "password": "%s"
                                }
                                """.formatted(username, password)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private long createPerson(
            String fullName,
            String dob,
            String pob,
            String sex,
            String alias,
            String address,
            String additionalFieldsJson)
            throws Exception {
        String payload = """
                {
                  "fullName": "%s",
                  "dateOfBirth": "%s",
                  "placeOfBirth": "%s",
                  "sex": "%s",
                  "alias": %s,
                  "address": %s,
                  "additionalFields": %s
                }
                """.formatted(
                        fullName,
                        dob,
                        pob,
                        sex,
                        alias == null ? "null" : "\"" + alias + "\"",
                        address == null ? "null" : "\"" + address + "\"",
                        additionalFieldsJson == null ? "null" : additionalFieldsJson);

        MvcResult result = mockMvc.perform(post("/persons")
                        .header(HttpHeaders.AUTHORIZATION, adminBearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private void createParentChild(long parentId, long childId) throws Exception {
        mockMvc.perform(post("/relationships/parent-child")
                        .header(HttpHeaders.AUTHORIZATION, adminBearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"parentId": %d, "childId": %d}
                                """.formatted(parentId, childId)))
                .andExpect(status().isCreated());
    }

    private long createPartnership(long personAId, long personBId, String status, String startDate) throws Exception {
        MvcResult result = mockMvc.perform(post("/relationships/partnerships")
                        .header(HttpHeaders.AUTHORIZATION, adminBearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "personAId": %d,
                                  "personBId": %d,
                                  "status": "%s",
                                  "startDate": "%s"
                                }
                                """.formatted(personAId, personBId, status, startDate)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }
}
