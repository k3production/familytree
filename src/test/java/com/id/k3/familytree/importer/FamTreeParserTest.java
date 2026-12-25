package com.id.k3.familytree.importer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.id.k3.familytree.common.DomainValidationException;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class FamTreeParserTest {

    @Test
    void cleanValueStripsWhitespaceAndPlaceholders() {
        assertThat(FamTreeParser.cleanValue(null)).isNull();
        assertThat(FamTreeParser.cleanValue("      ")).isNull();
        assertThat(FamTreeParser.cleanValue("???")).isNull();
        assertThat(FamTreeParser.cleanValue("?????")).isNull();
        assertThat(FamTreeParser.cleanValue("\\")).isNull();
        assertThat(FamTreeParser.cleanValue("  Wiraswasta  ")).isEqualTo("Wiraswasta");
    }

    @Test
    void normalizeFieldKeyAndDisplayName() {
        assertThat(FamTreeParser.normalizeFieldKey("HARI LAHIR")).isEqualTo("hari_lahir");
        assertThat(FamTreeParser.normalizeFieldKey("BINTANG, SHIO")).isEqualTo("bintang_shio");
        assertThat(FamTreeParser.normalizeFieldKey("PENYEBAB MENINGGAL, DIMAKAMKAN"))
                .isEqualTo("penyebab_meninggal_dimakamkan");

        assertThat(FamTreeParser.toDisplayName("HARI LAHIR")).isEqualTo("Hari Lahir");
        assertThat(FamTreeParser.toDisplayName("BINTANG, SHIO")).isEqualTo("Bintang, Shio");
    }

    @Test
    void parseHandlesBomSpouseSlotsAndAdditionalFields() {
        String dat = "\uFEFFHARI LAHIR\nALAMAT TERAKHIR\n";
        String nam = "Alice|1|05/03/1938|\nBob|2||\n";
        String gen = "1|05/03/1938|Bali|06/07/1999|Ubud|10|11|2|Denpasar|01/12/1964||||Selasa Pon|Jl. Mawar 1\n";

        var parsed = FamTreeParser.parse(stream(nam), stream(gen), stream(dat));

        assertThat(parsed.datFields()).extracting(FamTreeParser.DatField::normalizedKey)
                .containsExactly("hari_lahir", "alamat_terakhir");
        assertThat(parsed.namRecords()).containsKeys("1", "2");

        var gen1 = parsed.genRecords().get("1");
        assertThat(gen1.placeOfBirth()).isEqualTo("Bali");
        assertThat(gen1.rawDateOfDeath()).isEqualTo("06/07/1999");
        assertThat(gen1.placeOfDeath()).isEqualTo("Ubud");
        assertThat(gen1.parent1ExternalId()).isEqualTo("10");
        assertThat(gen1.parent2ExternalId()).isEqualTo("11");
        assertThat(gen1.spouses()).containsExactly(
                new FamTreeParser.SpouseRecord("2", "Denpasar", "01/12/1964"));
        assertThat(gen1.additionalValues()).containsExactly("Selasa Pon", "Jl. Mawar 1");
    }

    @Test
    void parseThrowsForTooFewColumnsInGen() {
        String dat = "F1\nF2\nF3\n";
        String nam = "Alice|1||\n";
        String gen = "1|||2\n";

        assertThatThrownBy(() -> FamTreeParser.parse(stream(nam), stream(gen), stream(dat)))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("GEN line 1");
    }

    private ByteArrayInputStream stream(String content) {
        return new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
    }
}
