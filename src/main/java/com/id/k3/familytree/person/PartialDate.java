package com.id.k3.familytree.person;

import com.id.k3.familytree.common.DomainValidationException;
import java.time.LocalDate;
import java.time.Year;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Typed representation of an optional partial date supporting either full ISO-8601 dates
 * ({@code yyyy-MM-dd}) or year-only values ({@code yyyy}).
 */
public sealed interface PartialDate permits PartialDate.FullDate, PartialDate.YearOnly {

    Pattern YEAR_PATTERN = Pattern.compile("\\d{4}");
    Pattern FULL_DATE_PATTERN = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");

    record FullDate(LocalDate date) implements PartialDate {}

    record YearOnly(Year year) implements PartialDate {}

    /**
     * Parses a trimmed date string into a {@link PartialDate}, returning empty for {@code null} or blank input.
     *
     * @throws DomainValidationException if the format or calendar date is invalid
     */
    static Optional<PartialDate> parseOptional(String raw, String fieldLabel) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String trimmed = raw.trim();
        if (YEAR_PATTERN.matcher(trimmed).matches()) {
            int yearValue = Integer.parseInt(trimmed);
            if (yearValue < 1) {
                throw new DomainValidationException(
                        fieldLabel + " must be a valid date in yyyy-MM-dd or yyyy format");
            }
            return Optional.of(new YearOnly(Year.of(yearValue)));
        }
        if (FULL_DATE_PATTERN.matcher(trimmed).matches()) {
            try {
                return Optional.of(new FullDate(LocalDate.parse(trimmed)));
            } catch (DateTimeParseException ex) {
                throw new DomainValidationException(
                        fieldLabel + " must be a valid date in yyyy-MM-dd or yyyy format");
            }
        }
        throw new DomainValidationException(fieldLabel + " must be a valid date in yyyy-MM-dd or yyyy format");
    }

    /**
     * Normalizes an optional date string to canonical {@code yyyy-MM-dd} or {@code yyyy} form (or {@code null}).
     */
    static String normalize(String raw, String fieldLabel) {
        return parseOptional(raw, fieldLabel).map(PartialDate::toCanonicalString).orElse(null);
    }

    default boolean isInFuture(LocalDate today) {
        return switch (this) {
            case FullDate(LocalDate date) -> date.isAfter(today);
            case YearOnly(Year year) -> year.getValue() > today.getYear();
        };
    }

    default boolean isBefore(PartialDate other) {
        return switch (this) {
            case FullDate(LocalDate selfDate) -> switch (other) {
                case FullDate(LocalDate otherDate) -> selfDate.isBefore(otherDate);
                case YearOnly(Year otherYear) -> selfDate.getYear() < otherYear.getValue();
            };
            case YearOnly(Year selfYear) -> switch (other) {
                case FullDate(LocalDate otherDate) -> selfYear.getValue() < otherDate.getYear();
                case YearOnly(Year otherYear) -> selfYear.getValue() < otherYear.getValue();
            };
        };
    }

    default String toCanonicalString() {
        return switch (this) {
            case FullDate(LocalDate date) -> date.toString();
            case YearOnly(Year year) -> String.format("%04d", year.getValue());
        };
    }
}
