package com.id.k3.familytree.additionalfield;

import com.id.k3.familytree.common.DomainValidationException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * Typed in-memory representation for dynamic additional field values persisted as strings.
 */
public sealed interface AdditionalFieldValue
        permits AdditionalFieldValue.NumberFieldValue,
                AdditionalFieldValue.StringFieldValue,
                AdditionalFieldValue.DateFieldValue {

    record NumberFieldValue(BigDecimal value) implements AdditionalFieldValue {}

    record StringFieldValue(String value) implements AdditionalFieldValue {}

    record DateFieldValue(LocalDate value) implements AdditionalFieldValue {}

    /**
     * Parses a raw string value according to the declared field type.
     */
    static AdditionalFieldValue parse(AdditionalFieldType type, String fieldName, String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            throw new DomainValidationException(
                    "Value for additional field '" + fieldName + "' must not be blank");
        }
        String trimmed = rawValue.trim();
        return switch (type) {
            case NUMBER -> parseNumber(fieldName, trimmed);
            case STRING -> new StringFieldValue(trimmed);
            case DATE -> parseDate(fieldName, trimmed);
        };
    }

    /**
     * Converts this typed value into its canonical database string representation.
     */
    default String toDatabaseString() {
        return switch (this) {
            case NumberFieldValue(BigDecimal value) -> value.toPlainString();
            case StringFieldValue(String value) -> value;
            case DateFieldValue(LocalDate value) -> value.toString();
        };
    }

    /**
     * Returns the strongly typed Java object for JSON serialization.
     */
    default Object toApiValue() {
        return switch (this) {
            case NumberFieldValue(BigDecimal value) -> value;
            case StringFieldValue(String value) -> value;
            case DateFieldValue(LocalDate value) -> value;
        };
    }

    private static NumberFieldValue parseNumber(String fieldName, String raw) {
        try {
            return new NumberFieldValue(new BigDecimal(raw));
        } catch (NumberFormatException ex) {
            throw new DomainValidationException(
                    "Invalid number value for additional field '" + fieldName + "'");
        }
    }

    private static DateFieldValue parseDate(String fieldName, String raw) {
        try {
            return new DateFieldValue(LocalDate.parse(raw));
        } catch (DateTimeParseException ex) {
            throw new DomainValidationException(
                    "Invalid ISO-8601 date value (yyyy-MM-dd) for additional field '" + fieldName + "'");
        }
    }
}
