package com.id.k3.familytree.photo;

import com.id.k3.familytree.photo.dto.PersonPhotoResponse;
import org.mapstruct.Mapper;

/**
 * MapStruct mapper for converting {@link PersonPhoto} entities to API DTOs.
 */
@Mapper(componentModel = "spring")
public interface PersonPhotoMapper {

    default PersonPhotoResponse toResponse(PersonPhoto photo) {
        String url = "/persons/" + photo.getPerson().getId() + "/photos/" + photo.getId();
        return new PersonPhotoResponse(
                photo.getId(),
                url,
                photo.getContentType(),
                photo.getFileSize(),
                photo.getCaption(),
                photo.isPrimary(),
                photo.getCreatedAt());
    }
}
