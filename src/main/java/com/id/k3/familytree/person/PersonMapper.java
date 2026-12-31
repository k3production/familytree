package com.id.k3.familytree.person;

import com.id.k3.familytree.additionalfield.AdditionalFieldDefinition;
import com.id.k3.familytree.additionalfield.AdditionalFieldValue;
import com.id.k3.familytree.person.dto.CreatePersonRequest;
import com.id.k3.familytree.person.dto.PersonAdditionalFieldDto;
import com.id.k3.familytree.person.dto.PersonResponse;
import com.id.k3.familytree.person.dto.UpdatePersonRequest;
import com.id.k3.familytree.photo.dto.PersonPhotoResponse;
import java.util.List;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

/**
 * MapStruct mapper between {@link Person} entities and API DTOs.
 */
@Mapper(componentModel = "spring")
public interface PersonMapper {

    @Mapping(target = "familyId", ignore = true)
    @Mapping(target = "createdByUserId", ignore = true)
    @Mapping(target = "piiVisibility", defaultValue = "MASKED")
    Person toEntity(CreatePersonRequest request);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.SET_TO_NULL)
    @Mapping(target = "familyId", ignore = true)
    @Mapping(target = "createdByUserId", ignore = true)
    @Mapping(target = "piiVisibility", nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void updateEntity(UpdatePersonRequest request, @MappingTarget Person person);

    @Mapping(target = "additionalFields", source = "additionalFields")
    @Mapping(target = "photos", source = "photos")
    PersonResponse toResponse(
            Person person,
            List<PersonAdditionalFieldDto> additionalFields,
            List<PersonPhotoResponse> photos);

    default PersonAdditionalFieldDto toAdditionalFieldDto(PersonAdditionalFieldValue entity) {
        AdditionalFieldDefinition definition = entity.getFieldDefinition();
        AdditionalFieldValue typedValue = AdditionalFieldValue.parse(
                definition.getFieldType(), definition.getName(), entity.getStringValue());
        return new PersonAdditionalFieldDto(
                definition.getName(),
                definition.getDisplayName(),
                definition.getFieldType(),
                typedValue.toApiValue(),
                definition.isSensitive());
    }
}
