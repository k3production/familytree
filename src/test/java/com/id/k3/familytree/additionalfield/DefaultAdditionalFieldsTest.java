package com.id.k3.familytree.additionalfield;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.Sort;

@DataJpaTest
class DefaultAdditionalFieldsTest {

    @Autowired
    private AdditionalFieldDefinitionRepository repository;

    @Test
    void liquibaseSeedsDefaultSensitiveEmailAndPhoneFields() {
        List<AdditionalFieldDefinition> fields = repository.findAll(Sort.by(Sort.Direction.ASC, "name"));

        assertThat(fields).hasSize(2);

        AdditionalFieldDefinition email = fields.get(0);
        assertThat(email.getName()).isEqualTo("email");
        assertThat(email.getDisplayName()).isEqualTo("Email");
        assertThat(email.getFieldType()).isEqualTo(AdditionalFieldType.STRING);
        assertThat(email.isSensitive()).isTrue();

        AdditionalFieldDefinition phone = fields.get(1);
        assertThat(phone.getName()).isEqualTo("phone");
        assertThat(phone.getDisplayName()).isEqualTo("Phone");
        assertThat(phone.getFieldType()).isEqualTo(AdditionalFieldType.STRING);
        assertThat(phone.isSensitive()).isTrue();
    }
}
