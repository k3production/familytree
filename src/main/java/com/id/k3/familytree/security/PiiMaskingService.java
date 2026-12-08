package com.id.k3.familytree.security;

import com.id.k3.familytree.person.dto.PersonResponse;
import com.id.k3.familytree.relationship.dto.PersonTreeNodeDto;
import com.id.k3.familytree.user.ControllerModule;
import com.id.k3.familytree.user.UserRole;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Masks sensitive person PII fields (exact date of birth and address) for living persons
 * ({@code dateOfDeath == null}) unless the current caller holds {@code ROLE_ADMIN} or
 * {@code ACCESS_PERSON_PII_READ}. Also provides centralized authority checks for PII write
 * and photo read access.
 */
@Component
public class PiiMaskingService {

    public static final String MASKED_ADDRESS = "***";

    public boolean canReadFullPii() {
        return hasAdminOrAuthority(ControllerModule.PERSON_PII.readAuthority());
    }

    public boolean canWriteFullPii() {
        return hasAdminOrAuthority(ControllerModule.PERSON_PII.writeAuthority());
    }

    public boolean canReadPhotos() {
        return hasAdminOrAuthority(ControllerModule.PHOTO.readAuthority());
    }

    public PersonResponse mask(PersonResponse response) {
        if (response == null || response.dateOfDeath() != null || canReadFullPii()) {
            return response;
        }
        return new PersonResponse(
                response.id(),
                response.fullName(),
                maskDateOfBirth(response.dateOfBirth()),
                response.dateOfDeath(),
                response.placeOfBirth(),
                response.sex(),
                response.alias(),
                maskAddress(response.address()),
                response.additionalFields(),
                response.photos());
    }

    public PersonTreeNodeDto mask(PersonTreeNodeDto node) {
        if (node == null || node.dateOfDeath() != null || canReadFullPii()) {
            return node;
        }
        return new PersonTreeNodeDto(
                node.id(),
                node.fullName(),
                maskDateOfBirth(node.dateOfBirth()),
                node.dateOfDeath(),
                node.placeOfBirth(),
                node.sex(),
                node.alias(),
                node.generationOffset());
    }

    private boolean hasAdminOrAuthority(String requiredAuthority) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        String adminRole = UserRole.ADMIN.authority();
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            String name = authority.getAuthority();
            if (adminRole.equals(name) || requiredAuthority.equals(name)) {
                return true;
            }
        }
        return false;
    }

    private String maskDateOfBirth(String dateOfBirth) {
        if (dateOfBirth == null || dateOfBirth.length() < 4) {
            return dateOfBirth;
        }
        return dateOfBirth.substring(0, 4);
    }

    private String maskAddress(String address) {
        return address == null ? null : MASKED_ADDRESS;
    }
}
