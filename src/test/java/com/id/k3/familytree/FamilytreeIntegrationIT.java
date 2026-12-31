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
import com.id.k3.familytree.family.Family;
import com.id.k3.familytree.family.FamilyRepository;
import com.id.k3.familytree.person.PersonAdditionalFieldValueRepository;
import com.id.k3.familytree.person.PersonRepository;
import com.id.k3.familytree.relationship.ParentChildRelationshipRepository;
import com.id.k3.familytree.relationship.PartnershipRelationshipRepository;
import com.id.k3.familytree.user.AppUserRepository;
import com.id.k3.familytree.user.FamilyMembershipRepository;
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

    @Autowired
    private FamilyMembershipRepository membershipRepository;

    @Autowired
    private FamilyRepository familyRepository;

    private String globalAdminBearerToken;
    private String adminBearerToken;
    private long defaultFamilyId;

    @BeforeEach
    void cleanDatabase() throws Exception {
        partnershipRepository.deleteAll();
        parentChildRepository.deleteAll();
        additionalFieldValueRepository.deleteAll();
        membershipRepository.deleteAll();
        personRepository.deleteAll();
        additionalFieldDefinitionRepository.deleteAll();
        userRepository.findAll().stream()
                .filter(user -> !"admin".equals(user.getUsername()))
                .forEach(userRepository::delete);
        familyRepository.deleteAll();

        defaultFamilyId = familyRepository.save(new Family("Primary Family", "Test family")).getId();
        globalAdminBearerToken = "Bearer " + loginAndGetToken("admin", "admin123");
        adminBearerToken = "Bearer " + switchFamilyAndGetToken(globalAdminBearerToken, defaultFamilyId);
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

    @Test
    void linkedUserLineageSpouseAndPiiVisibilityEndToEnd() throws Exception {
        long grandparent = createPerson("Grandparent", "1940-01-10", "Denpasar", "M", null, "Jl. GP 1", null);
        long parent = createPerson("Parent", "1965-02-15", "Denpasar", "M", null, "Jl. Parent 2", null);
        long self = createPerson("Self Member", "1990-03-20", "Denpasar", "M", null, "Jl. Self 3", null);
        long sibling = createPerson("Sibling", "1992-04-25", "Denpasar", "F", null, "Jl. Sibling 4", null);
        long spouse = createPerson("Current Spouse", "1991-05-12", "Denpasar", "F", null, "Jl. Spouse 5", null);
        long exSpouse = createPerson("Ex Spouse", "1989-06-18", "Denpasar", "F", null, "Jl. Ex 6", null);
        long child = createPerson("Child", "2015-07-08", "Denpasar", "M", null, "Jl. Child 7", null);
        long childSpouse = createPerson("Child Spouse", "2015-08-09", "Denpasar", "F", null, "Jl. ChildSpouse 8", null);
        long grandchild = createPerson("Grandchild", "2024-09-10", "Denpasar", "F", null, "Jl. GC 9", null);

        createParentChild(grandparent, parent);
        createParentChild(parent, self);
        createParentChild(parent, sibling);
        createParentChild(self, child);
        createParentChild(child, grandchild);
        createPartnership(self, spouse, "SPOUSE", "2014-01-01");
        createPartnership(self, exSpouse, "EX_SPOUSE", "2010-01-01");
        createPartnership(child, childSpouse, "SPOUSE", "2023-01-01");

        long selfUserId = createLinkedUser("self_user", "memberPassword123", self);
        createLinkedUser("child_spouse_user", "memberPassword123", childSpouse);
        createLinkedUser("sibling_user", "memberPassword123", sibling);

        String selfBearer = "Bearer " + loginAndGetToken("self_user", "memberPassword123");
        String childSpouseBearer = "Bearer " + loginAndGetToken("child_spouse_user", "memberPassword123");
        String siblingBearer = "Bearer " + loginAndGetToken("sibling_user", "memberPassword123");

        // Self, ancestors (parent, grandparent), descendants (child, grandchild), and current spouse are unmasked
        for (long unmaskedId : new long[] {grandparent, parent, self, spouse, child, grandchild}) {
            mockMvc.perform(get("/persons/{id}", unmaskedId).header(HttpHeaders.AUTHORIZATION, selfBearer))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.dateOfBirth").value(org.hamcrest.Matchers.matchesPattern("\\d{4}-\\d{2}-\\d{2}")))
                    .andExpect(jsonPath("$.address").value(org.hamcrest.Matchers.not("***")));
        }

        // Sibling, ex-spouse, and descendant's spouse (default MASKED) are masked
        for (long maskedId : new long[] {sibling, exSpouse, childSpouse}) {
            mockMvc.perform(get("/persons/{id}", maskedId).header(HttpHeaders.AUTHORIZATION, selfBearer))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.dateOfBirth").value(org.hamcrest.Matchers.matchesPattern("\\d{4}")))
                    .andExpect(jsonPath("$.address").value("***"));
        }

        // Child's spouse opts in to UNMASKED_TO_PARENTS via self-service endpoint
        mockMvc.perform(patch("/persons/me/privacy")
                        .header(HttpHeaders.AUTHORIZATION, childSpouseBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"piiVisibility": "UNMASKED_TO_PARENTS"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.piiVisibility").value("UNMASKED_TO_PARENTS"));

        // Self (ancestor of child) now sees childSpouse unmasked, while sibling (not an ancestor of child) still sees masked
        mockMvc.perform(get("/persons/{id}", childSpouse).header(HttpHeaders.AUTHORIZATION, selfBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dateOfBirth").value("2015-08-09"))
                .andExpect(jsonPath("$.address").value("Jl. ChildSpouse 8"));

        mockMvc.perform(get("/persons/{id}", childSpouse).header(HttpHeaders.AUTHORIZATION, siblingBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dateOfBirth").value("2015"))
                .andExpect(jsonPath("$.address").value("***"));

        // Child's spouse switches to UNMASKED_TO_ALL -> sibling also sees unmasked
        mockMvc.perform(patch("/persons/me/privacy")
                        .header(HttpHeaders.AUTHORIZATION, childSpouseBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"piiVisibility": "UNMASKED_TO_ALL"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(get("/persons/{id}", childSpouse).header(HttpHeaders.AUTHORIZATION, siblingBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dateOfBirth").value("2015-08-09"))
                .andExpect(jsonPath("$.address").value("Jl. ChildSpouse 8"));

        // Deleting a linked person cleanly unlinks the user (ON DELETE SET NULL)
        mockMvc.perform(delete("/persons/{id}", self).header(HttpHeaders.AUTHORIZATION, adminBearerToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/users/{id}", selfUserId).header(HttpHeaders.AUTHORIZATION, adminBearerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.personId").doesNotExist());
    }

    @Test
    void multiFamilyIsolationAdminSwitchingAndFamilyAdminRolesEndToEnd() throws Exception {
        // Global admin without active family gets 400 on family-scoped endpoints
        mockMvc.perform(post("/persons/search")
                        .header(HttpHeaders.AUTHORIZATION, globalAdminBearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        // Global admin creates Family B and a GLOBAL additional field
        long familyBId = createFamily("Family B", "Second family");
        mockMvc.perform(post("/additional-fields")
                        .header(HttpHeaders.AUTHORIZATION, globalAdminBearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "blood_type",
                                  "displayName": "Blood Type",
                                  "fieldType": "STRING",
                                  "scope": "GLOBAL"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.scope").value("GLOBAL"));

        // Create a person in Primary Family (defaultFamilyId)
        long personAId = createPerson("Alice Family A", "1990-01-01", "Denpasar", "F", null, null, null);

        // Global admin switches to Family B and creates a person there
        String adminFamilyBToken = "Bearer " + switchFamilyAndGetToken(globalAdminBearerToken, familyBId);
        MvcResult personBRes = mockMvc.perform(post("/persons")
                        .header(HttpHeaders.AUTHORIZATION, adminFamilyBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Bob Family B",
                                  "dateOfBirth": "1988-02-02",
                                  "placeOfBirth": "Jakarta"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        long personBId = objectMapper.readTree(personBRes.getResponse().getContentAsString()).get("id").asLong();

        // Admin in Family B cannot see Person A (404)
        mockMvc.perform(get("/persons/{id}", personAId).header(HttpHeaders.AUTHORIZATION, adminFamilyBToken))
                .andExpect(status().isNotFound());

        // Create FAMILY_ADMIN for Family A
        mockMvc.perform(post("/users")
                        .header(HttpHeaders.AUTHORIZATION, globalAdminBearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "fam_admin_a",
                                  "password": "password123",
                                  "fullName": "Family A Admin",
                                  "role": "FAMILY_ADMIN",
                                  "familyId": %d
                                }
                                """.formatted(defaultFamilyId)))
                .andExpect(status().isCreated());
        String famAdminAToken = "Bearer " + loginAndGetToken("fam_admin_a", "password123");

        // FAMILY_ADMIN can view & update own family, cannot access Family B or switch families
        mockMvc.perform(put("/families/{id}", defaultFamilyId)
                        .header(HttpHeaders.AUTHORIZATION, famAdminAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Primary Family Renamed", "description": "Updated by Family Admin"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Primary Family Renamed"));

        mockMvc.perform(get("/families/{id}", familyBId).header(HttpHeaders.AUTHORIZATION, famAdminAToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/auth/switch-family")
                        .header(HttpHeaders.AUTHORIZATION, famAdminAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"familyId": %d}
                                """.formatted(familyBId)))
                .andExpect(status().isForbidden());

        // FAMILY_ADMIN can add FAMILY-scoped additional field, cannot add GLOBAL additional field
        mockMvc.perform(post("/additional-fields")
                        .header(HttpHeaders.AUTHORIZATION, famAdminAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "clan_a",
                                  "displayName": "Clan A",
                                  "fieldType": "STRING",
                                  "scope": "FAMILY"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.scope").value("FAMILY"))
                .andExpect(jsonPath("$.familyId").value(defaultFamilyId));

        mockMvc.perform(post("/additional-fields")
                        .header(HttpHeaders.AUTHORIZATION, famAdminAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "global_attempt",
                                  "displayName": "Global Attempt",
                                  "fieldType": "STRING",
                                  "scope": "GLOBAL"
                                }
                                """))
                .andExpect(status().isForbidden());

        // Family A sees both GLOBAL (blood_type) and FAMILY (clan_a); Family B sees only GLOBAL (blood_type)
        mockMvc.perform(get("/additional-fields").header(HttpHeaders.AUTHORIZATION, famAdminAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(get("/additional-fields").header(HttpHeaders.AUTHORIZATION, adminFamilyBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("blood_type"));

        // FAMILY_ADMIN cannot see Person B
        mockMvc.perform(get("/persons/{id}", personBId).header(HttpHeaders.AUTHORIZATION, famAdminAToken))
                .andExpect(status().isNotFound());

        // Global ADMIN links fam_admin_a into Family B as a read-only USER linked to Person B
        mockMvc.perform(post("/families/{familyId}/memberships", familyBId)
                        .header(HttpHeaders.AUTHORIZATION, globalAdminBearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "fam_admin_a",
                                  "role": "USER",
                                  "personId": %d,
                                  "controllerAccess": {
                                    "PERSON": "READ"
                                  }
                                }
                                """.formatted(personBId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.familyId").value(familyBId));

        // Multi-family user logs in -> starts with activeFamilyId=null and 2 memberships
        MvcResult multiLogin = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username": "fam_admin_a", "password": "password123!"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeFamilyId").doesNotExist())
                .andExpect(jsonPath("$.memberships.length()").value(2))
                .andReturn();
        String multiBaseToken =
                "Bearer " + objectMapper.readTree(multiLogin.getResponse().getContentAsString()).get("accessToken").asText();

        // Switches to Family B -> sees Person B (read-only), cannot create person in Family B, cannot see Person A
        String multiInBToken = "Bearer " + switchFamilyAndGetToken(multiBaseToken, familyBId);
        mockMvc.perform(get("/persons/{id}", personBId).header(HttpHeaders.AUTHORIZATION, multiInBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Bob Family B"));
        mockMvc.perform(get("/persons/{id}", personAId).header(HttpHeaders.AUTHORIZATION, multiInBToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/persons")
                        .header(HttpHeaders.AUTHORIZATION, multiInBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName": "Blocked In B"}
                                """))
                .andExpect(status().isForbidden());
    }

    private long createFamily(String name, String description) throws Exception {
        MvcResult result = mockMvc.perform(post("/families")
                        .header(HttpHeaders.AUTHORIZATION, globalAdminBearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "%s", "description": "%s"}
                                """.formatted(name, description)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private String switchFamilyAndGetToken(String bearerToken, Long familyId) throws Exception {
        MvcResult result = mockMvc.perform(post("/auth/switch-family")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"familyId": %s}
                                """.formatted(familyId == null ? "null" : familyId.toString())))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private long createLinkedUser(String username, String password, long personId) throws Exception {
        MvcResult result = mockMvc.perform(post("/users")
                        .header(HttpHeaders.AUTHORIZATION, adminBearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "%s",
                                  "password": "%s",
                                  "fullName": "%s",
                                  "role": "USER",
                                  "personId": %d,
                                  "controllerAccess": {
                                    "PERSON": "READ",
                                    "TREE": "READ"
                                  }
                                }
                                """.formatted(username, password, username, personId)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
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
        JsonNode responseBody = objectMapper.readTree(result.getResponse().getContentAsString());
        String token = responseBody.get("accessToken").asText();
        if (responseBody.path("mustChangePassword").asBoolean(false)) {
            mockMvc.perform(post("/auth/change-password")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "currentPassword": "%s",
                                      "newPassword": "%s!"
                                    }
                                    """.formatted(password, password)))
                    .andExpect(status().isNoContent());
        }
        return token;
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
