package com.id.k3.familytree.importer;

import com.id.k3.familytree.common.DomainValidationException;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Parses pipe-delimited FamTree DOS input files ({@code *.nam}, {@code *.gen}, {@code *.dat}).
 */
final class FamTreeParser {

    private static final int NAM_MIN_COLUMNS = 3;
    private static final int GEN_FIXED_PREFIX_COLUMNS = 7;
    private static final int SPOUSE_TRIPLET_SIZE = 3;
    private static final int MAX_FIELD_KEY_LENGTH = 100;
    private static final Pattern NON_ALNUM_RUN = Pattern.compile("[^a-z0-9]+");
    private static final Pattern PLACEHOLDER_ONLY = Pattern.compile("^[?\\s\\\\]+$");

    private FamTreeParser() {}

    record NamRecord(String externalId, String fullName, String rawDateOfBirth) {}

    record SpouseRecord(String spouseExternalId, String marriagePlace, String rawMarriageDate) {}

    record GenRecord(
            String externalId,
            String rawDateOfBirth,
            String placeOfBirth,
            String rawDateOfDeath,
            String placeOfDeath,
            String parent1ExternalId,
            String parent2ExternalId,
            List<SpouseRecord> spouses,
            List<String> additionalValues) {}

    record DatField(String normalizedKey, String displayName) {}

    record ParsedFamTreeData(
            Map<String, NamRecord> namRecords,
            Map<String, GenRecord> genRecords,
            List<DatField> datFields,
            List<String> warnings) {}

    static ParsedFamTreeData parse(InputStream namStream, InputStream genStream, InputStream datStream) {
        List<String> warnings = new ArrayList<>();
        List<DatField> datFields = parseDat(datStream);
        Map<String, NamRecord> namRecords = parseNam(namStream, warnings);
        Map<String, GenRecord> genRecords = parseGen(genStream, datFields.size(), warnings);
        return new ParsedFamTreeData(namRecords, genRecords, datFields, warnings);
    }

    static List<DatField> parseDat(InputStream datStream) {
        List<DatField> fields = new ArrayList<>();
        for (String line : readNonEmptyLines(datStream)) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String key = normalizeFieldKey(trimmed);
            if (key.isEmpty()) {
                throw new DomainValidationException("Invalid field name in DAT file: " + trimmed);
            }
            fields.add(new DatField(key, toDisplayName(trimmed)));
        }
        return fields;
    }

    static Map<String, NamRecord> parseNam(InputStream namStream, List<String> warnings) {
        Map<String, NamRecord> records = new LinkedHashMap<>();
        int lineNumber = 0;
        for (String line : readNonEmptyLines(namStream)) {
            lineNumber++;
            String[] cols = line.split("\\|", -1);
            if (cols.length < NAM_MIN_COLUMNS) {
                throw new DomainValidationException(
                        "Invalid NAM line " + lineNumber + ": expected at least 3 columns");
            }
            String fullName = cols[0].trim();
            String externalId = cols[1].trim();
            String rawDob = cols[2].trim();
            if (externalId.isEmpty() || fullName.isEmpty()) {
                warnings.add("NAM line " + lineNumber + ": skipped row with blank name or ID");
                continue;
            }
            if (records.containsKey(externalId)) {
                warnings.add("NAM line " + lineNumber + ": duplicate ID '" + externalId + "' ignored");
                continue;
            }
            records.put(externalId, new NamRecord(externalId, fullName, rawDob));
        }
        return records;
    }

    static Map<String, GenRecord> parseGen(InputStream genStream, int datFieldCount, List<String> warnings) {
        Map<String, GenRecord> records = new LinkedHashMap<>();
        int minColumns = GEN_FIXED_PREFIX_COLUMNS + datFieldCount;
        int lineNumber = 0;
        for (String line : readNonEmptyLines(genStream)) {
            lineNumber++;
            String[] cols = line.split("\\|", -1);
            if (cols.length < minColumns) {
                throw new DomainValidationException(
                        "Invalid GEN line " + lineNumber + ": expected at least " + minColumns
                                + " columns, found " + cols.length);
            }
            String externalId = cols[0].trim();
            if (externalId.isEmpty()) {
                warnings.add("GEN line " + lineNumber + ": skipped row with blank ID");
                continue;
            }
            if (records.containsKey(externalId)) {
                warnings.add("GEN line " + lineNumber + ": duplicate ID '" + externalId + "' ignored");
                continue;
            }
            int additionalStart = cols.length - datFieldCount;
            List<SpouseRecord> spouses = new ArrayList<>();
            for (int idx = GEN_FIXED_PREFIX_COLUMNS; idx + SPOUSE_TRIPLET_SIZE <= additionalStart; idx += SPOUSE_TRIPLET_SIZE) {
                String spouseId = emptyToNull(cols[idx]);
                String marriagePlace = cleanValue(cols[idx + 1]);
                String rawMarriageDate = cols[idx + 2].trim();
                if (spouseId != null) {
                    spouses.add(new SpouseRecord(spouseId, marriagePlace, rawMarriageDate));
                }
            }
            List<String> additionalValues = new ArrayList<>(datFieldCount);
            for (int i = 0; i < datFieldCount; i++) {
                additionalValues.add(cleanValue(cols[additionalStart + i]));
            }
            records.put(
                    externalId,
                    new GenRecord(
                            externalId,
                            cols[1].trim(),
                            cleanValue(cols[2]),
                            cols[3].trim(),
                            cleanValue(cols[4]),
                            emptyToNull(cols[5]),
                            emptyToNull(cols[6]),
                            spouses,
                            additionalValues));
        }
        return records;
    }

    static String cleanValue(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || PLACEHOLDER_ONLY.matcher(trimmed).matches()) {
            return null;
        }
        return trimmed;
    }

    static String normalizeFieldKey(String label) {
        String lower = label.trim().toLowerCase(Locale.ROOT);
        String collapsed = NON_ALNUM_RUN.matcher(lower).replaceAll("_");
        String trimmed = collapsed.replaceAll("^_+|_+$", "");
        if (trimmed.length() > MAX_FIELD_KEY_LENGTH) {
            return trimmed.substring(0, MAX_FIELD_KEY_LENGTH).replaceAll("_+$", "");
        }
        return trimmed;
    }

    static String toDisplayName(String label) {
        String trimmed = label.trim();
        StringBuilder result = new StringBuilder(trimmed.length());
        boolean capitalizeNext = true;
        for (int i = 0; i < trimmed.length(); i++) {
            char ch = trimmed.charAt(i);
            if (Character.isLetter(ch)) {
                result.append(capitalizeNext ? Character.toUpperCase(ch) : Character.toLowerCase(ch));
                capitalizeNext = false;
            } else {
                result.append(ch);
                capitalizeNext = Character.isWhitespace(ch) || ch == ',' || ch == '/' || ch == '-';
            }
        }
        return result.toString();
    }

    private static String emptyToNull(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static List<String> readNonEmptyLines(InputStream inputStream) {
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String line;
            boolean firstLine = true;
            while ((line = reader.readLine()) != null) {
                if (firstLine && !line.isEmpty() && line.charAt(0) == '\uFEFF') {
                    line = line.substring(1);
                }
                firstLine = false;
                if (!line.isEmpty()) {
                    lines.add(line);
                }
            }
            return lines;
        } catch (IOException ex) {
            throw new DomainValidationException("Failed to read import file: " + ex.getMessage());
        }
    }
}
