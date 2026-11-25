package com.id.k3.familytree.additionalfield;

import com.id.k3.familytree.additionalfield.dto.AdditionalFieldResponse;
import java.util.List;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface AdditionalFieldMapper {

    AdditionalFieldResponse toResponse(AdditionalFieldDefinition entity);

    List<AdditionalFieldResponse> toResponseList(List<AdditionalFieldDefinition> entities);
}
