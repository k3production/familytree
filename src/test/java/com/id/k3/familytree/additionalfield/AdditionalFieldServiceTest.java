package com.id.k3.familytree.additionalfield;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.id.k3.familytree.additionalfield.dto.AdditionalFieldResponse;
import com.id.k3.familytree.additionalfield.dto.CreateAdditionalFieldRequest;
import com.id.k3.familytree.additionalfield.dto.UpdateAdditionalFieldRequest;
import com.id.k3.familytree.common.ResourceConflictException;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.security.FamilyContextService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AdditionalFieldServiceTest {

    @Mock
    private AdditionalFieldDefinitionRepository repository;

    @Mock
    private FamilyContextService familyContextService;

    private AdditionalFieldService service;

    @BeforeEach
    void setUp() {
        AdditionalFieldMapper mapper = Mappers.getMapper(AdditionalFieldMapper.class);
        service = new AdditionalFieldService(repository, mapper, familyContextService);
        lenient().when(familyContextService.isGlobalAdmin()).thenReturn(true);
        lenient().when(familyContextService.getCurrentFamilyId()).thenReturn(Optional.empty());
    }

    @Test
    void createSavesNormalizedGlobalDefinitionForGlobalAdmin() {
        CreateAdditionalFieldRequest request = new CreateAdditionalFieldRequest(
                "occupation", "  Occupation  ", AdditionalFieldType.STRING, true, AdditionalFieldScope.GLOBAL);

        when(repository.existsByNameIgnoreCase("occupation")).thenReturn(false);
        when(repository.save(any(AdditionalFieldDefinition.class))).thenAnswer(invocation -> {
            AdditionalFieldDefinition saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 1L);
            return saved;
        });

        AdditionalFieldResponse response = service.create(request);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.name()).isEqualTo("occupation");
        assertThat(response.displayName()).isEqualTo("Occupation");
        assertThat(response.fieldType()).isEqualTo(AdditionalFieldType.STRING);
        assertThat(response.scope()).isEqualTo(AdditionalFieldScope.GLOBAL);
        assertThat(response.familyId()).isNull();
    }

    @Test
    void createSavesFamilyScopedDefinitionForFamilyAdmin() {
        when(familyContextService.isGlobalAdmin()).thenReturn(false);
        when(familyContextService.requireCurrentFamilyId()).thenReturn(10L);
        when(repository.existsByNameIgnoreCaseAndFamilyIdIsNull("clan")).thenReturn(false);
        when(repository.existsByNameIgnoreCaseAndFamilyId("clan", 10L)).thenReturn(false);
        when(repository.save(any(AdditionalFieldDefinition.class))).thenAnswer(invocation -> {
            AdditionalFieldDefinition saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 2L);
            return saved;
        });

        CreateAdditionalFieldRequest request =
                new CreateAdditionalFieldRequest("clan", "Clan Name", AdditionalFieldType.STRING);
        AdditionalFieldResponse response = service.create(request);

        assertThat(response.scope()).isEqualTo(AdditionalFieldScope.FAMILY);
        assertThat(response.familyId()).isEqualTo(10L);
    }

    @Test
    void familyAdminCannotCreateOrModifyGlobalDefinition() {
        when(familyContextService.isGlobalAdmin()).thenReturn(false);
        CreateAdditionalFieldRequest globalRequest = new CreateAdditionalFieldRequest(
                "national_id", "National ID", AdditionalFieldType.STRING, true, AdditionalFieldScope.GLOBAL);

        assertThatThrownBy(() -> service.create(globalRequest))
                .isInstanceOf(AccessDeniedException.class);

        when(familyContextService.requireCurrentFamilyId()).thenReturn(10L);
        AdditionalFieldDefinition globalDef = new AdditionalFieldDefinition(
                "email", "Email", AdditionalFieldType.STRING, true, AdditionalFieldScope.GLOBAL, null);
        ReflectionTestUtils.setField(globalDef, "id", 1L);
        when(repository.findByIdVisibleForFamily(1L, 10L)).thenReturn(Optional.of(globalDef));

        assertThatThrownBy(() -> service.update(1L, new UpdateAdditionalFieldRequest("New Email")))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.delete(1L)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void createRejectsDuplicateName() {
        CreateAdditionalFieldRequest request =
                new CreateAdditionalFieldRequest("occupation", "Occupation", AdditionalFieldType.STRING);
        when(repository.existsByNameIgnoreCase("occupation")).thenReturn(true);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(ResourceConflictException.class)
                .hasMessageContaining("occupation");
        verify(repository, never()).save(any());
    }

    @Test
    void listAllReturnsSortedDefinitions() {
        AdditionalFieldDefinition d1 =
                new AdditionalFieldDefinition("blood_type", "Blood Type", AdditionalFieldType.STRING);
        ReflectionTestUtils.setField(d1, "id", 2L);
        when(repository.findByFamilyIdIsNullOrderByNameAsc()).thenReturn(List.of(d1));

        List<AdditionalFieldResponse> list = service.listAll();

        assertThat(list).hasSize(1);
        assertThat(list.get(0).name()).isEqualTo("blood_type");
    }

    @Test
    void getByIdThrowsNotFoundWhenMissing() {
        when(repository.findById(42L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getById(42L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("42");
    }

    @Test
    void updateUpdatesDisplayNameOnly() {
        AdditionalFieldDefinition existing =
                new AdditionalFieldDefinition("height_cm", "Height", AdditionalFieldType.NUMBER);
        ReflectionTestUtils.setField(existing, "id", 5L);

        when(repository.findById(5L)).thenReturn(Optional.of(existing));
        when(repository.save(existing)).thenReturn(existing);

        AdditionalFieldResponse response = service.update(5L, new UpdateAdditionalFieldRequest("  Height (cm) "));

        assertThat(response.name()).isEqualTo("height_cm");
        assertThat(response.displayName()).isEqualTo("Height (cm)");
        assertThat(response.fieldType()).isEqualTo(AdditionalFieldType.NUMBER);
    }

    @Test
    void deleteRemovesExistingAndThrowsWhenMissing() {
        AdditionalFieldDefinition existing =
                new AdditionalFieldDefinition("height_cm", "Height", AdditionalFieldType.NUMBER);
        ReflectionTestUtils.setField(existing, "id", 3L);
        when(repository.findById(3L)).thenReturn(Optional.of(existing));
        when(repository.findById(99L)).thenReturn(Optional.empty());

        service.delete(3L);
        verify(repository).delete(existing);

        assertThatThrownBy(() -> service.delete(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
