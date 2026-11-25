package com.id.k3.familytree.additionalfield;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.id.k3.familytree.additionalfield.dto.AdditionalFieldResponse;
import com.id.k3.familytree.additionalfield.dto.CreateAdditionalFieldRequest;
import com.id.k3.familytree.additionalfield.dto.UpdateAdditionalFieldRequest;
import com.id.k3.familytree.common.ResourceConflictException;
import com.id.k3.familytree.common.ResourceNotFoundException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AdditionalFieldServiceTest {

    @Mock
    private AdditionalFieldDefinitionRepository repository;

    private AdditionalFieldService service;

    @BeforeEach
    void setUp() {
        AdditionalFieldMapper mapper = Mappers.getMapper(AdditionalFieldMapper.class);
        service = new AdditionalFieldService(repository, mapper);
    }

    @Test
    void createSavesNormalizedDefinition() {
        CreateAdditionalFieldRequest request =
                new CreateAdditionalFieldRequest("occupation", "  Occupation  ", AdditionalFieldType.STRING);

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
        when(repository.findAll(Sort.by(Sort.Direction.ASC, "name"))).thenReturn(List.of(d1));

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
        when(repository.existsById(3L)).thenReturn(true);
        when(repository.existsById(99L)).thenReturn(false);

        service.delete(3L);
        verify(repository).deleteById(3L);

        assertThatThrownBy(() -> service.delete(99L))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(repository, never()).deleteById(99L);
    }
}
