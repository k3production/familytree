package com.id.k3.familytree.importer;

import com.id.k3.familytree.additionalfield.AdditionalFieldDefinition;
import com.id.k3.familytree.additionalfield.AdditionalFieldDefinitionRepository;
import com.id.k3.familytree.additionalfield.AdditionalFieldScope;
import com.id.k3.familytree.additionalfield.AdditionalFieldType;
import com.id.k3.familytree.common.DomainValidationException;
import com.id.k3.familytree.family.FamilyService;
import com.id.k3.familytree.importer.FamTreeDateParser.ParsedLocalDate;
import com.id.k3.familytree.importer.FamTreeDateParser.ParsedPartialDate;
import com.id.k3.familytree.importer.FamTreeParser.DatField;
import com.id.k3.familytree.importer.FamTreeParser.GenRecord;
import com.id.k3.familytree.importer.FamTreeParser.NamRecord;
import com.id.k3.familytree.importer.FamTreeParser.ParsedFamTreeData;
import com.id.k3.familytree.importer.FamTreeParser.SpouseRecord;
import com.id.k3.familytree.importer.dto.ImportResultResponse;
import com.id.k3.familytree.person.Person;
import com.id.k3.familytree.person.PersonAdditionalFieldValue;
import com.id.k3.familytree.person.PersonAdditionalFieldValueRepository;
import com.id.k3.familytree.person.PersonRepository;
import com.id.k3.familytree.person.PiiVisibility;
import com.id.k3.familytree.relationship.ParentChildRelationship;
import com.id.k3.familytree.relationship.ParentChildRelationshipRepository;
import com.id.k3.familytree.relationship.PartnershipRelationship;
import com.id.k3.familytree.relationship.PartnershipRelationshipRepository;
import com.id.k3.familytree.relationship.PartnershipStatus;
import com.id.k3.familytree.security.FamilyContextService;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Imports family tree data from legacy FamTree DOS files ({@code *.nam}, {@code *.gen}, {@code *.dat}).
 */
@RequiredArgsConstructor
@Service
public class FamTreeImportService {

    private static final String ADDRESS_FIELD_KEY = "alamat_terakhir";
    private static final String PLACE_OF_DEATH_FIELD_KEY = "place_of_death";
    private static final String PLACE_OF_DEATH_DISPLAY_NAME = "Place of Death";
    private static final int MAX_ADDITIONAL_VALUE_LENGTH = 1000;

    private final PersonRepository personRepository;
    private final AdditionalFieldDefinitionRepository additionalFieldDefinitionRepository;
    private final PersonAdditionalFieldValueRepository personAdditionalFieldValueRepository;
    private final ParentChildRelationshipRepository parentChildRelationshipRepository;
    private final PartnershipRelationshipRepository partnershipRelationshipRepository;
    private final FamilyContextService familyContextService;
    private final FamilyService familyService;

    @Transactional
    public ImportResultResponse importData(
            MultipartFile namFile, MultipartFile genFile, MultipartFile datFile) {
        return importData(namFile, genFile, datFile, false);
    }

    @Transactional
    public ImportResultResponse importData(
            MultipartFile namFile, MultipartFile genFile, MultipartFile datFile, boolean resetBeforeImport) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        validateFileNotEmpty(namFile, "namFile");
        validateFileNotEmpty(genFile, "genFile");
        validateFileNotEmpty(datFile, "datFile");

        ParsedFamTreeData parsed;
        try (var namIn = namFile.getInputStream();
                var genIn = genFile.getInputStream();
                var datIn = datFile.getInputStream()) {
            parsed = FamTreeParser.parse(namIn, genIn, datIn);
        } catch (IOException ex) {
            throw new DomainValidationException("Failed to read uploaded import files: " + ex.getMessage());
        }

        if (resetBeforeImport) {
            familyService.resetFamilyData(familyId);
        }

        List<String> warnings = new ArrayList<>(parsed.warnings());
        Map<String, GenRecord> genRecords = parsed.genRecords();
        Map<String, NamRecord> namRecords = parsed.namRecords();

        for (String genId : genRecords.keySet()) {
            if (!namRecords.containsKey(genId)) {
                warnings.add("GEN ID '" + genId + "' has no matching entry in NAM file; skipped");
            }
        }

        int definitionsCreated = 0;
        Map<String, AdditionalFieldDefinition> definitionCache = new HashMap<>();
        List<AdditionalFieldDefinition> datDefinitions = new ArrayList<>(parsed.datFields().size());
        for (DatField datField : parsed.datFields()) {
            if (ADDRESS_FIELD_KEY.equals(datField.normalizedKey())) {
                datDefinitions.add(null);
                continue;
            }
            AdditionalFieldDefinition def = definitionCache.get(datField.normalizedKey());
            if (def == null) {
                var existing = additionalFieldDefinitionRepository.findByNameIgnoreCaseVisibleForFamily(
                        datField.normalizedKey(), familyId);
                if (existing.isPresent()) {
                    def = existing.get();
                } else {
                    def = additionalFieldDefinitionRepository.save(new AdditionalFieldDefinition(
                            datField.normalizedKey(),
                            datField.displayName(),
                            AdditionalFieldType.STRING,
                            true,
                            AdditionalFieldScope.FAMILY,
                            familyId));
                    definitionsCreated++;
                }
                definitionCache.put(datField.normalizedKey(), def);
            }
            datDefinitions.add(def);
        }

        boolean hasPlaceOfDeath = genRecords.values().stream()
                .anyMatch(g -> g.placeOfDeath() != null && namRecords.containsKey(g.externalId()));
        AdditionalFieldDefinition placeOfDeathDef = null;
        if (hasPlaceOfDeath) {
            var existing = additionalFieldDefinitionRepository.findByNameIgnoreCaseVisibleForFamily(
                    PLACE_OF_DEATH_FIELD_KEY, familyId);
            if (existing.isPresent()) {
                placeOfDeathDef = existing.get();
            } else {
                placeOfDeathDef = additionalFieldDefinitionRepository.save(new AdditionalFieldDefinition(
                        PLACE_OF_DEATH_FIELD_KEY,
                        PLACE_OF_DEATH_DISPLAY_NAME,
                        AdditionalFieldType.STRING,
                        true,
                        AdditionalFieldScope.FAMILY,
                        familyId));
                definitionsCreated++;
            }
        }

        Map<String, Person> personByExternalId = new LinkedHashMap<>();
        for (NamRecord nam : namRecords.values()) {
            GenRecord gen = genRecords.get(nam.externalId());
            String rawDob = resolveDateOfBirth(nam, gen, warnings);
            String normalizedDob = parsePartialDateWithWarning(rawDob, "date of birth", nam.externalId(), warnings);
            String normalizedDod = gen != null
                    ? parsePartialDateWithWarning(gen.rawDateOfDeath(), "date of death", nam.externalId(), warnings)
                    : null;
            String placeOfBirth = gen != null ? gen.placeOfBirth() : null;
            String address = extractAddress(gen, parsed.datFields());

            Person person = new Person(
                    familyId,
                    nam.fullName(),
                    normalizedDob,
                    normalizedDod,
                    placeOfBirth,
                    null,
                    null,
                    address,
                    PiiVisibility.MASKED);
            personByExternalId.put(nam.externalId(), person);
        }
        personRepository.saveAll(personByExternalId.values());

        List<PersonAdditionalFieldValue> fieldValuesToSave = new ArrayList<>();
        for (GenRecord gen : genRecords.values()) {
            Person person = personByExternalId.get(gen.externalId());
            if (person == null) {
                continue;
            }
            if (placeOfDeathDef != null && gen.placeOfDeath() != null) {
                addAdditionalValueIfValid(
                        fieldValuesToSave, person, placeOfDeathDef, gen.placeOfDeath(), gen.externalId(), warnings);
            }
            for (int i = 0; i < datDefinitions.size(); i++) {
                AdditionalFieldDefinition def = datDefinitions.get(i);
                if (def == null) {
                    continue;
                }
                String value = gen.additionalValues().get(i);
                if (value != null) {
                    addAdditionalValueIfValid(fieldValuesToSave, person, def, value, gen.externalId(), warnings);
                }
            }
        }
        personAdditionalFieldValueRepository.saveAll(fieldValuesToSave);

        Set<String> parentChildKeys = new HashSet<>();
        List<ParentChildRelationship> parentChildToSave = new ArrayList<>();
        for (GenRecord gen : genRecords.values()) {
            Person child = personByExternalId.get(gen.externalId());
            if (child == null) {
                continue;
            }
            addParentChildIfValid(
                    gen.parent1ExternalId(), child, gen.externalId(), personByExternalId, parentChildKeys, parentChildToSave, warnings);
            addParentChildIfValid(
                    gen.parent2ExternalId(), child, gen.externalId(), personByExternalId, parentChildKeys, parentChildToSave, warnings);
        }
        parentChildRelationshipRepository.saveAll(parentChildToSave);

        Map<String, PartnershipRelationship> partnershipsByPair = new LinkedHashMap<>();
        for (GenRecord gen : genRecords.values()) {
            Person person = personByExternalId.get(gen.externalId());
            if (person == null) {
                continue;
            }
            for (SpouseRecord spouseRecord : gen.spouses()) {
                Person spouse = personByExternalId.get(spouseRecord.spouseExternalId());
                if (spouse == null) {
                    warnings.add("ID '" + gen.externalId() + "': spouse ID '"
                            + spouseRecord.spouseExternalId() + "' not found in NAM file");
                    continue;
                }
                if (person.getId().equals(spouse.getId())) {
                    warnings.add("ID '" + gen.externalId() + "': self-partnership ignored");
                    continue;
                }
                ParsedLocalDate parsedMarriageDate = FamTreeDateParser.parseLocalDate(spouseRecord.rawMarriageDate());
                if (parsedMarriageDate.invalid()) {
                    warnings.add("ID '" + gen.externalId() + "': invalid marriage date '"
                            + spouseRecord.rawMarriageDate() + "' ignored");
                }
                Person personA = person.getId() < spouse.getId() ? person : spouse;
                Person personB = person.getId() < spouse.getId() ? spouse : person;
                String pairKey = personA.getId() + ":" + personB.getId();
                PartnershipRelationship existing = partnershipsByPair.get(pairKey);
                if (existing == null) {
                    partnershipsByPair.put(
                            pairKey,
                            new PartnershipRelationship(
                                    personA, personB, PartnershipStatus.SPOUSE, parsedMarriageDate.date(), null));
                } else if (existing.getStartDate() == null && parsedMarriageDate.date() != null) {
                    LocalDate startDate = parsedMarriageDate.date();
                    existing.setStartDate(startDate);
                }
            }
        }
        partnershipRelationshipRepository.saveAll(partnershipsByPair.values());

        return new ImportResultResponse(
                ImportSource.FAMTREE,
                personByExternalId.size(),
                parentChildToSave.size(),
                partnershipsByPair.size(),
                definitionsCreated,
                fieldValuesToSave.size(),
                warnings);
    }

    private void addParentChildIfValid(
            String parentExternalId,
            Person child,
            String childExternalId,
            Map<String, Person> personByExternalId,
            Set<String> seenKeys,
            List<ParentChildRelationship> out,
            List<String> warnings) {
        if (parentExternalId == null) {
            return;
        }
        Person parent = personByExternalId.get(parentExternalId);
        if (parent == null) {
            warnings.add("ID '" + childExternalId + "': parent ID '" + parentExternalId + "' not found in NAM file");
            return;
        }
        if (parent.getId().equals(child.getId())) {
            warnings.add("ID '" + childExternalId + "': self-parent relationship ignored");
            return;
        }
        String key = parent.getId() + ":" + child.getId();
        if (seenKeys.add(key)) {
            out.add(new ParentChildRelationship(parent, child));
        }
    }

    private void addAdditionalValueIfValid(
            List<PersonAdditionalFieldValue> out,
            Person person,
            AdditionalFieldDefinition def,
            String value,
            String externalId,
            List<String> warnings) {
        if (value.length() > MAX_ADDITIONAL_VALUE_LENGTH) {
            warnings.add("ID '" + externalId + "': field '" + def.getName()
                    + "' truncated to " + MAX_ADDITIONAL_VALUE_LENGTH + " characters");
            out.add(new PersonAdditionalFieldValue(person, def, value.substring(0, MAX_ADDITIONAL_VALUE_LENGTH)));
            return;
        }
        out.add(new PersonAdditionalFieldValue(person, def, value));
    }

    private String resolveDateOfBirth(NamRecord nam, GenRecord gen, List<String> warnings) {
        String namDob = nam.rawDateOfBirth();
        String genDob = gen != null ? gen.rawDateOfBirth() : "";
        if (gen == null) {
            return namDob;
        }
        if (namDob.equals(genDob)) {
            return namDob;
        }
        if (namDob.isEmpty() && !genDob.isEmpty()) {
            warnings.add("ID '" + nam.externalId() + "': DOB blank in NAM, using GEN value '" + genDob + "'");
            return genDob;
        }
        if (!namDob.isEmpty() && genDob.isEmpty()) {
            warnings.add("ID '" + nam.externalId() + "': DOB blank in GEN, using NAM value '" + namDob + "'");
            return namDob;
        }
        warnings.add("ID '" + nam.externalId() + "': DOB mismatch NAM='" + namDob + "' vs GEN='"
                + genDob + "', using GEN value");
        return genDob;
    }

    private String parsePartialDateWithWarning(
            String raw, String fieldLabel, String externalId, List<String> warnings) {
        ParsedPartialDate parsed = FamTreeDateParser.parsePartialDate(raw);
        if (parsed.invalid()) {
            warnings.add("ID '" + externalId + "': invalid " + fieldLabel + " '" + raw + "' ignored");
        }
        return parsed.canonical();
    }

    private String extractAddress(GenRecord gen, List<DatField> datFields) {
        if (gen == null) {
            return null;
        }
        for (int i = 0; i < datFields.size(); i++) {
            if (ADDRESS_FIELD_KEY.equals(datFields.get(i).normalizedKey())) {
                return gen.additionalValues().get(i);
            }
        }
        return null;
    }

    private void validateFileNotEmpty(MultipartFile file, String paramName) {
        if (file == null || file.isEmpty()) {
            throw new DomainValidationException(paramName + " must not be empty");
        }
    }
}
