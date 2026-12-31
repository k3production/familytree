package com.id.k3.familytree.importer;

import static org.assertj.core.api.Assertions.assertThat;

import com.id.k3.familytree.additionalfield.AdditionalFieldDefinition;
import com.id.k3.familytree.additionalfield.AdditionalFieldDefinitionRepository;
import com.id.k3.familytree.additionalfield.AdditionalFieldScope;
import com.id.k3.familytree.additionalfield.AdditionalFieldType;
import com.id.k3.familytree.family.Family;
import com.id.k3.familytree.family.FamilyMapper;
import com.id.k3.familytree.family.FamilyRepository;
import com.id.k3.familytree.family.FamilyService;
import com.id.k3.familytree.person.Person;
import com.id.k3.familytree.person.PersonAdditionalFieldValue;
import com.id.k3.familytree.person.PersonAdditionalFieldValueRepository;
import com.id.k3.familytree.person.PersonRepository;
import com.id.k3.familytree.relationship.ParentChildRelationship;
import com.id.k3.familytree.relationship.ParentChildRelationshipRepository;
import com.id.k3.familytree.relationship.PartnershipRelationship;
import com.id.k3.familytree.relationship.PartnershipRelationshipRepository;
import com.id.k3.familytree.relationship.PartnershipStatus;
import com.id.k3.familytree.security.FamilyContextService;
import com.id.k3.familytree.security.PiiAuditLogger;
import com.id.k3.familytree.user.AppUser;
import com.id.k3.familytree.user.AppUserRepository;
import com.id.k3.familytree.user.FamilyMembership;
import com.id.k3.familytree.user.FamilyMembershipRepository;
import com.id.k3.familytree.user.FamilyRole;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@DataJpaTest
@Import({FamTreeImportService.class, FamilyService.class})
class FamTreeImportServiceTest {

    @Autowired
    private FamTreeImportService importService;

    @Autowired
    private FamilyRepository familyRepository;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private FamilyMembershipRepository membershipRepository;

    @MockitoBean
    private FamilyContextService familyContextService;

    @MockitoBean
    private FamilyMapper familyMapper;

    @MockitoBean
    private PiiAuditLogger piiAuditLogger;

    @Autowired
    private PersonRepository personRepository;

    @Autowired
    private AdditionalFieldDefinitionRepository definitionRepository;

    @Autowired
    private PersonAdditionalFieldValueRepository fieldValueRepository;

    @Autowired
    private ParentChildRelationshipRepository parentChildRepository;

    @Autowired
    private PartnershipRelationshipRepository partnershipRepository;

    @Test
    void importsPersonsRelationshipsPartnershipsDeathFieldsAddressAndWarnings() {
        Long familyId = familyRepository.save(new Family("Imported Family", null)).getId();
        Mockito.when(familyContextService.requireCurrentFamilyId()).thenReturn(familyId);

        String dat = String.join("\n",
                "HARI LAHIR",
                "BINTANG, SHIO",
                "PEKERJAAN",
                "ALAMAT TERAKHIR",
                "PENYEBAB MENINGGAL, DIMAKAMKAN");

        String nam = String.join("\n",
                "Father Name|1|c. 1895|",
                "Mother Name|2||",
                "Child Name|3||",
                "Spouse Name|4|11/25/1944|");

        // 24 columns: id|dob|pob|dod|pod|p1|p2|s1|s1p|s1d|s2|s2p|s2d|s3|s3p|s3d|s4|s4p|s4d|f1|f2|f3|f4|f5
        String gen = String.join("\n",
                "1|c. 1895|Mas, Bali|13/05/2013|Tarukan Mas|||2|Mas Bali|??/??/????||||||||||?????|\\|Petani|Jl. Father 1|Sakit Tua",
                "2|??/??/????|Ubud, Bali|99/99/2013||||1|Mas Bali|??/??/????||||||||||||||",
                "3|05/03/1938|Mas Ubud|06/07/1999|RS Bali|1|2|4|Mas Bali|01/12/1964||||||||||Selasa Pon|Taurus|Wiraswasta|Jl. Child 3|Mendadak",
                "4|11/25/1944|Singaraja|||||3|Mas Bali|01/12/1964||||||||||Sabtu Umanis|Sagitarius|   |      |");

        var result = importService.importData(
                file("namFile", "TEST.NAM", nam),
                file("genFile", "TEST.GEN", gen),
                file("datFile", "TEST.DAT", dat));

        assertThat(result.source()).isEqualTo(ImportSource.FAMTREE);
        assertThat(result.personsImported()).isEqualTo(4);
        assertThat(result.parentChildRelationshipsImported()).isEqualTo(2);
        assertThat(result.partnershipsImported()).isEqualTo(2);
        // 4 from DAT (ALAMAT TERAKHIR excluded, mapped to Person.address) + 1 place_of_death
        assertThat(result.additionalFieldDefinitionsCreated()).isEqualTo(5);
        assertThat(result.warnings()).anyMatch(w -> w.contains("ID '2'") && w.contains("invalid date of death"));
        assertThat(result.warnings()).anyMatch(w -> w.contains("ID '3'") && w.contains("DOB blank in NAM"));

        List<Person> persons = personRepository.findAll();
        Person father = findByName(persons, "Father Name");
        Person child = findByName(persons, "Child Name");
        Person spouse = findByName(persons, "Spouse Name");

        assertThat(father.getDateOfBirth()).isEqualTo("1895~");
        assertThat(father.getDateOfDeath()).isEqualTo("2013-05-13");
        assertThat(father.getAddress()).isEqualTo("Jl. Father 1");

        assertThat(child.getDateOfBirth()).isEqualTo("1938-05-03");
        assertThat(child.getDateOfDeath()).isEqualTo("1999-06-07");
        assertThat(child.getPlaceOfBirth()).isEqualTo("Mas Ubud");
        assertThat(child.getAddress()).isEqualTo("Jl. Child 3");

        assertThat(spouse.getAddress()).isNull();

        List<AdditionalFieldDefinition> defs = definitionRepository.findAll();
        assertThat(defs).allMatch(AdditionalFieldDefinition::isSensitive);
        assertThat(defs.stream().filter(d -> d.getScope() == AdditionalFieldScope.FAMILY).toList())
                .allMatch(d -> familyId.equals(d.getFamilyId()));
        assertThat(defs).extracting(AdditionalFieldDefinition::getName)
                .doesNotContain("alamat_terakhir")
                .contains("place_of_death", "hari_lahir", "bintang_shio", "pekerjaan", "penyebab_meninggal_dimakamkan");

        List<PersonAdditionalFieldValue> fatherValues = fieldValueRepository.findAll().stream()
                .filter(v -> v.getPerson().getId().equals(father.getId()))
                .toList();
        // hari_lahir='?????' and bintang_shio='\' treated as empty!
        assertThat(fatherValues).extracting(v -> v.getFieldDefinition().getName())
                .containsExactlyInAnyOrder("place_of_death", "pekerjaan", "penyebab_meninggal_dimakamkan");

        List<ParentChildRelationship> pcEdges = parentChildRepository.findAll();
        assertThat(pcEdges).hasSize(2)
                .allMatch(e -> e.getChild().getId().equals(child.getId()));

        List<PartnershipRelationship> partnerships = partnershipRepository.findAll();
        assertThat(partnerships).hasSize(2)
                .allMatch(p -> p.getPersonA().getId() < p.getPersonB().getId())
                .allMatch(p -> p.getStatus() == PartnershipStatus.SPOUSE);

        PartnershipRelationship childSpouseEdge = partnerships.stream()
                .filter(p -> p.getPersonA().getId().equals(Math.min(child.getId(), spouse.getId()))
                        && p.getPersonB().getId().equals(Math.max(child.getId(), spouse.getId())))
                .findFirst()
                .orElseThrow();
        assertThat(childSpouseEdge.getStartDate()).isEqualTo(LocalDate.of(1964, 1, 12));
    }

    @Test
    void resetBeforeImportClearsOnlyTargetFamilyAndUnlinksMemberships() {
        Family targetFamily = familyRepository.save(new Family("Target Family", null));
        Family otherFamily = familyRepository.save(new Family("Other Family", null));
        Mockito.when(familyContextService.isGlobalAdmin()).thenReturn(true);
        Mockito.when(familyContextService.requireCurrentFamilyId()).thenReturn(targetFamily.getId());

        Person oldTargetPerson = personRepository.save(
                new Person(targetFamily.getId(), "Old Target Person", "1950", null, null, null, null, null, null));
        Person otherFamilyPerson = personRepository.save(
                new Person(otherFamily.getId(), "Other Family Person", "1960", null, null, null, null, null, null));

        AdditionalFieldDefinition oldTargetField = definitionRepository.save(new AdditionalFieldDefinition(
                "old_field", "Old Field", AdditionalFieldType.STRING, true, AdditionalFieldScope.FAMILY, targetFamily.getId()));
        AdditionalFieldDefinition otherField = definitionRepository.save(new AdditionalFieldDefinition(
                "other_field", "Other Field", AdditionalFieldType.STRING, true, AdditionalFieldScope.FAMILY, otherFamily.getId()));
        fieldValueRepository.save(new PersonAdditionalFieldValue(oldTargetPerson, oldTargetField, "stale"));
        fieldValueRepository.save(new PersonAdditionalFieldValue(otherFamilyPerson, otherField, "keep"));

        AppUser user = appUserRepository.save(new AppUser("member1", "hash", "Member One", null, false, true));
        FamilyMembership membership = membershipRepository.save(
                new FamilyMembership(user, targetFamily, FamilyRole.USER, oldTargetPerson.getId(), Map.of()));

        String dat = "PEKERJAAN";
        String nam = "Fresh Person|1|c 1922|";
        String gen = "1|c 1922|Bali|||||||||||||||||||Petani";

        var result = importService.importData(
                file("namFile", "NEW.NAM", nam),
                file("genFile", "NEW.GEN", gen),
                file("datFile", "NEW.DAT", dat),
                true);

        assertThat(result.personsImported()).isEqualTo(1);
        assertThat(result.warnings()).isEmpty();

        List<Person> remainingPersons = personRepository.findAll();
        assertThat(remainingPersons).extracting(Person::getFullName)
                .containsExactlyInAnyOrder("Fresh Person", "Other Family Person");
        assertThat(findByName(remainingPersons, "Fresh Person").getDateOfBirth()).isEqualTo("1922~");

        FamilyMembership reloadedMembership = membershipRepository.findById(membership.getId()).orElseThrow();
        assertThat(reloadedMembership.getPersonId()).isNull();

        List<AdditionalFieldDefinition> defs = definitionRepository.findAll();
        assertThat(defs).extracting(AdditionalFieldDefinition::getName)
                .doesNotContain("old_field")
                .contains("pekerjaan", "other_field", "email", "phone");
    }

    private Person findByName(List<Person> persons, String fullName) {
        return persons.stream()
                .filter(p -> fullName.equals(p.getFullName()))
                .findFirst()
                .orElseThrow();
    }

    private MockMultipartFile file(String paramName, String filename, String content) {
        return new MockMultipartFile(paramName, filename, "text/plain", content.getBytes(StandardCharsets.UTF_8));
    }
}
