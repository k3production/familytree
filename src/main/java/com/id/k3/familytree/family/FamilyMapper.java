package com.id.k3.familytree.family;

import com.id.k3.familytree.family.dto.FamilyResponse;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface FamilyMapper {

    FamilyResponse toResponse(Family entity);
}
