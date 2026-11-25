package com.id.k3.familytree.additionalfield;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.id.k3.familytree.additionalfield.AdditionalFieldValue.DateFieldValue;
import com.id.k3.familytree.additionalfield.AdditionalFieldValue.NumberFieldValue;
import com.id.k3.familytree.additionalfield.AdditionalFieldValue.StringFieldValue;
import com.id.k3.familytree.common.DomainValidationException;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class AdditionalFieldValueTest {

    @Test
    void parsesAndFormatsNumberField() {
        AdditionalFieldValue parsed = AdditionalFieldValue.parse(AdditionalFieldType.NUMBER, "height_cm", " 172.50 ");

        assertThat(parsed).isInstanceOf(NumberFieldValue.class);
        assertThat(parsed.toApiValue()).isEqualTo(new BigDecimal("172.50"));
        assertThat(parsed.toDatabaseString()).isEqualTo("172.50");
    }

    @Test
    void parsesAndFormatsStringField() {
        AdditionalFieldValue parsed =
                AdditionalFieldValue.parse(AdditionalFieldType.STRING, "occupation", "  Software Engineer  ");

        assertThat(parsed).isInstanceOf(StringFieldValue.class);
        assertThat(parsed.toApiValue()).isEqualTo("Software Engineer");
        assertThat(parsed.toDatabaseString()).isEqualTo("Software Engineer");
    }

    @Test
    void parsesAndFormatsDateField() {
        AdditionalFieldValue parsed = AdditionalFieldValue.parse(AdditionalFieldType.DATE, "graduation", " 2005-08-17 ");

        assertThat(parsed).isInstanceOf(DateFieldValue.class);
        assertThat(parsed.toApiValue()).isEqualTo(LocalDate.of(2005, 8, 17));
        assertThat(parsed.toDatabaseString()).isEqualTo("2005-08-17");
    }

    @Test
    void rejectsBlankAndInvalidTypedValues() {
        assertThatThrownBy(() -> AdditionalFieldValue.parse(AdditionalFieldType.STRING, "notes", "   "))
                .isInstanceOf(DomainValidationException.class);
        assertThatThrownBy(() -> AdditionalFieldValue.parse(AdditionalFieldType.NUMBER, "age", "not-a-number"))
                .isInstanceOf(DomainValidationException.class);
        assertThatThrownBy(() -> AdditionalFieldValue.parse(AdditionalFieldType.DATE, "anniversary", "17-08-2005"))
                .isInstanceOf(DomainValidationException.class);
    }
}
