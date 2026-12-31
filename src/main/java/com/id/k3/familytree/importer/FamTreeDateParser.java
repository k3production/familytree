package com.id.k3.familytree.importer;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses legacy FamTree DOS date strings into canonical {@code PartialDate} strings or {@link LocalDate} values.
 */
final class FamTreeDateParser {

    private static final DateTimeFormatter MM_DD_YYYY =
            DateTimeFormatter.ofPattern("MM/dd/uuuu").withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter DD_MM_YYYY =
            DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT);
    private static final Pattern FULL_DATE_PATTERN = Pattern.compile("^\\d{2}/\\d{2}/\\d{4}$");
    private static final Pattern PARTIAL_YEAR_PATTERN = Pattern.compile("^(?:\\?\\?|\\d{2})/\\?\\?/(\\d{4})$");
    private static final Pattern CIRCA_YEAR_PATTERN = Pattern.compile("^c[.,]?\\s*(\\d{4})\\?*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern UNKNOWN_PATTERN = Pattern.compile("^[?\\s/\\-]+$");

    private FamTreeDateParser() {}

    record ParsedPartialDate(String canonical, boolean invalid) {}

    record ParsedLocalDate(LocalDate date, boolean invalid) {}

    static ParsedPartialDate parsePartialDate(String raw) {
        if (raw == null) {
            return new ParsedPartialDate(null, false);
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || UNKNOWN_PATTERN.matcher(trimmed).matches()) {
            return new ParsedPartialDate(null, false);
        }
        if (FULL_DATE_PATTERN.matcher(trimmed).matches()) {
            try {
                LocalDate parsed = parseFullDate(trimmed);
                return new ParsedPartialDate(parsed.toString(), false);
            } catch (DateTimeParseException ex) {
                return new ParsedPartialDate(null, true);
            }
        }
        Matcher partialMatcher = PARTIAL_YEAR_PATTERN.matcher(trimmed);
        if (partialMatcher.matches()) {
            return new ParsedPartialDate(partialMatcher.group(1), false);
        }
        Matcher circaMatcher = CIRCA_YEAR_PATTERN.matcher(trimmed);
        if (circaMatcher.matches()) {
            return new ParsedPartialDate(circaMatcher.group(1) + "~", false);
        }
        return new ParsedPartialDate(null, true);
    }

    static ParsedLocalDate parseLocalDate(String raw) {
        if (raw == null) {
            return new ParsedLocalDate(null, false);
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || UNKNOWN_PATTERN.matcher(trimmed).matches()) {
            return new ParsedLocalDate(null, false);
        }
        if (FULL_DATE_PATTERN.matcher(trimmed).matches()) {
            try {
                return new ParsedLocalDate(parseFullDate(trimmed), false);
            } catch (DateTimeParseException ex) {
                return new ParsedLocalDate(null, true);
            }
        }
        if (PARTIAL_YEAR_PATTERN.matcher(trimmed).matches()
                || CIRCA_YEAR_PATTERN.matcher(trimmed).matches()) {
            return new ParsedLocalDate(null, false);
        }
        return new ParsedLocalDate(null, true);
    }

    private static LocalDate parseFullDate(String trimmed) {
        try {
            return LocalDate.parse(trimmed, MM_DD_YYYY);
        } catch (DateTimeParseException primaryEx) {
            return LocalDate.parse(trimmed, DD_MM_YYYY);
        }
    }
}
