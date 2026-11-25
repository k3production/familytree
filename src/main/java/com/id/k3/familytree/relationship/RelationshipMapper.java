package com.id.k3.familytree.relationship;

import com.id.k3.familytree.person.Person;
import com.id.k3.familytree.relationship.dto.ParentChildEdgeDto;
import com.id.k3.familytree.relationship.dto.ParentChildResponse;
import com.id.k3.familytree.relationship.dto.PartnershipEdgeDto;
import com.id.k3.familytree.relationship.dto.PartnershipResponse;
import com.id.k3.familytree.relationship.dto.PersonTreeNodeDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * MapStruct mapper for relationship and family graph DTOs.
 */
@Mapper(componentModel = "spring")
public interface RelationshipMapper {

    @Mapping(target = "parentId", source = "parent.id")
    @Mapping(target = "childId", source = "child.id")
    ParentChildResponse toParentChildResponse(ParentChildRelationship entity);

    @Mapping(target = "relationshipId", source = "id")
    @Mapping(target = "parentId", source = "parent.id")
    @Mapping(target = "childId", source = "child.id")
    ParentChildEdgeDto toParentChildEdge(ParentChildRelationship entity);

    @Mapping(target = "personAId", source = "personA.id")
    @Mapping(target = "personBId", source = "personB.id")
    PartnershipResponse toPartnershipResponse(PartnershipRelationship entity);

    @Mapping(target = "relationshipId", source = "id")
    @Mapping(target = "personAId", source = "personA.id")
    @Mapping(target = "personBId", source = "personB.id")
    PartnershipEdgeDto toPartnershipEdge(PartnershipRelationship entity);

    @Mapping(target = "generationOffset", source = "generationOffset")
    PersonTreeNodeDto toTreeNode(Person person, int generationOffset);
}
