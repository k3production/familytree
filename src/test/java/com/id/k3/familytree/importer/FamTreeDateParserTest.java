package com.id.k3.familytree.importer;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class FamTreeDateParserTest {

    @Test
    void parsePartialDateHandlesValidUnknownPartialCircaAndInvalid() {
        assertThat(FamTreeDateParser.parsePartialDate("05/03/1938"))
                .isEqualTo(new FamTreeDateParser.ParsedPartialDate("1938-05-03", false));
        assertThat(FamTreeDateParser.parsePartialDate("??/??/1927"))
                .isEqualTo(new FamTreeDateParser.ParsedPartialDate("1927", false));
        assertThat(FamTreeDateParser.parsePartialDate("06/??/1982"))
                .isEqualTo(new FamTreeDateParser.ParsedPartialDate("1982", false));
        assertThat(FamTreeDateParser.parsePartialDate("c. 1895"))
                .isEqualTo(new FamTreeDateParser.ParsedPartialDate("1895", false));
        assertThat(FamTreeDateParser.parsePartialDate("c.1910"))
                .isEqualTo(new FamTreeDateParser.ParsedPartialDate("1910", false));
        assertThat(FamTreeDateParser.parsePartialDate("c. 1951??"))
                .isEqualTo(new FamTreeDateParser.ParsedPartialDate("1951", false));
        assertThat(FamTreeDateParser.parsePartialDate("??/??/????"))
                .isEqualTo(new FamTreeDateParser.ParsedPartialDate(null, false));
        assertThat(FamTreeDateParser.parsePartialDate("   "))
                .isEqualTo(new FamTreeDateParser.ParsedPartialDate(null, false));
        assertThat(FamTreeDateParser.parsePartialDate("13/05/2013"))
                .isEqualTo(new FamTreeDateParser.ParsedPartialDate(null, true));
    }

    @Test
    void parseLocalDateReturnsDateOnlyForFullValidDates() {
        assertThat(FamTreeDateParser.parseLocalDate("01/12/1964"))
                .isEqualTo(new FamTreeDateParser.ParsedLocalDate(LocalDate.of(1964, 1, 12), false));
        assertThat(FamTreeDateParser.parseLocalDate("??/??/1964"))
                .isEqualTo(new FamTreeDateParser.ParsedLocalDate(null, false));
        assertThat(FamTreeDateParser.parseLocalDate("c. 1951??"))
                .isEqualTo(new FamTreeDateParser.ParsedLocalDate(null, false));
        assertThat(FamTreeDateParser.parseLocalDate("??/??/????"))
                .isEqualTo(new FamTreeDateParser.ParsedLocalDate(null, false));
        assertThat(FamTreeDateParser.parseLocalDate("99/99/1999"))
                .isEqualTo(new FamTreeDateParser.ParsedLocalDate(null, true));
    }
}
