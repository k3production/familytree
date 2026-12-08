package com.id.k3.familytree.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.id.k3.familytree.person.PersonSex;
import com.id.k3.familytree.person.dto.PersonResponse;
import com.id.k3.familytree.relationship.dto.PersonTreeNodeDto;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

class PiiMaskingServiceTest {

    private final PiiMaskingService maskingService = new PiiMaskingService();

    private final PersonResponse livingPerson = new PersonResponse(
            1L, "Ketut Surata", "1944-01-16", null, "Denpasar", PersonSex.M, "Surata", "Jl. Merdeka 10", List.of(), List.of());

    private final PersonResponse deceasedPerson = new PersonResponse(
            3L,
            "I Made Ancestor",
            "1910-03-15",
            LocalDate.of(1995, 7, 20),
            "Denpasar",
            PersonSex.M,
            null,
            "Jl. Veteran 5",
            List.of(),
            List.of());

    private final PersonTreeNodeDto livingNode =
            new PersonTreeNodeDto(1L, "Ketut Surata", "1944-01-16", null, "Denpasar", PersonSex.M, "Surata", 0);

    private final PersonTreeNodeDto deceasedNode = new PersonTreeNodeDto(
            3L, "I Made Ancestor", "1910-03-15", LocalDate.of(1995, 7, 20), "Denpasar", PersonSex.M, null, -2);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void returnsUnmaskedPiiForAdmin() {
        authenticate("ROLE_ADMIN");

        PersonResponse maskedPerson = maskingService.mask(livingPerson);
        PersonTreeNodeDto maskedNode = maskingService.mask(livingNode);

        assertThat(maskedPerson.dateOfBirth()).isEqualTo("1944-01-16");
        assertThat(maskedPerson.address()).isEqualTo("Jl. Merdeka 10");
        assertThat(maskedNode.dateOfBirth()).isEqualTo("1944-01-16");
        assertThat(maskingService.canWriteFullPii()).isTrue();
        assertThat(maskingService.canReadPhotos()).isTrue();
    }

    @Test
    void returnsUnmaskedPiiForUserWithPersonPiiReadAuthority() {
        authenticate("ROLE_USER", "ACCESS_PERSON_READ", "ACCESS_PERSON_PII_READ");

        PersonResponse maskedPerson = maskingService.mask(livingPerson);

        assertThat(maskedPerson.dateOfBirth()).isEqualTo("1944-01-16");
        assertThat(maskedPerson.address()).isEqualTo("Jl. Merdeka 10");
        assertThat(maskingService.canWriteFullPii()).isFalse();
        assertThat(maskingService.canReadPhotos()).isFalse();
    }

    @Test
    void masksAddressAndDateOfBirthToYearOnlyForLivingPerson() {
        authenticate("ROLE_USER", "ACCESS_PERSON_READ");

        PersonResponse maskedPerson = maskingService.mask(livingPerson);
        PersonTreeNodeDto maskedNode = maskingService.mask(livingNode);

        assertThat(maskedPerson.dateOfBirth()).isEqualTo("1944");
        assertThat(maskedPerson.dateOfDeath()).isNull();
        assertThat(maskedPerson.address()).isEqualTo(PiiMaskingService.MASKED_ADDRESS);
        assertThat(maskedNode.dateOfBirth()).isEqualTo("1944");
    }

    @Test
    void doesNotMaskDeceasedRelativesForStandardUser() {
        authenticate("ROLE_USER", "ACCESS_PERSON_READ");

        PersonResponse unmaskedPerson = maskingService.mask(deceasedPerson);
        PersonTreeNodeDto unmaskedNode = maskingService.mask(deceasedNode);

        assertThat(unmaskedPerson.dateOfBirth()).isEqualTo("1910-03-15");
        assertThat(unmaskedPerson.dateOfDeath()).isEqualTo(LocalDate.of(1995, 7, 20));
        assertThat(unmaskedPerson.address()).isEqualTo("Jl. Veteran 5");
        assertThat(unmaskedNode.dateOfBirth()).isEqualTo("1910-03-15");
        assertThat(unmaskedNode.dateOfDeath()).isEqualTo(LocalDate.of(1995, 7, 20));
    }

    @Test
    void masksPiiWhenUnauthenticatedAndPreservesNullAddress() {
        PersonResponse withoutAddress = new PersonResponse(
                2L, "Etty", "1949-01-31", null, "Singaraja", PersonSex.F, null, null, List.of(), List.of());

        PersonResponse masked = maskingService.mask(withoutAddress);

        assertThat(masked.dateOfBirth()).isEqualTo("1949");
        assertThat(masked.dateOfDeath()).isNull();
        assertThat(masked.address()).isNull();
    }

    @Test
    void recognizesPiiWriteAndPhotoReadAuthorities() {
        authenticate("ROLE_USER", "ACCESS_PERSON_PII_WRITE", "ACCESS_PHOTO_READ");

        assertThat(maskingService.canWriteFullPii()).isTrue();
        assertThat(maskingService.canReadPhotos()).isTrue();
        assertThat(maskingService.canReadFullPii()).isFalse();
    }

    private void authenticate(String... authorities) {
        List<SimpleGrantedAuthority> granted =
                List.of(authorities).stream().map(SimpleGrantedAuthority::new).toList();
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated("tester", "n/a", granted));
    }
}
