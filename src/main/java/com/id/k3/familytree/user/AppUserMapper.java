package com.id.k3.familytree.user;

import com.id.k3.familytree.user.dto.UserResponse;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface AppUserMapper {

    UserResponse toResponse(AppUser entity);
}
