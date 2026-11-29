package com.kntro.reqsai.discovery.application.service;

import com.kntro.reqsai.discovery.application.service.TestCaseExporter.Language;
import com.kntro.reqsai.discovery.domain.model.StoryStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Application: Test case exporter")
class TestCaseExporterTest {

    private static final UUID STORY = UUID.fromString("019756a0-1234-7abc-8def-000000000010");

    private static TestCase testCase(int number, String title, List<String> given, List<String> steps, String then) {
        return new TestCase(STORY, "Reservar una mesa", StoryStatus.APPROVED, UUID.randomUUID(), number, title,
                given, steps, then);
    }

    @Test
    @DisplayName("the CSV has a header and one row per case with the story it comes from")
    void should_write_one_row_per_case() {
        String csv = TestCaseExporter.csv(List.of(
                testCase(1, "Camino feliz", List.of("hay mesas libres"), List.of("reserva"), "recibe confirmación"),
                testCase(2, "Sin mesas", List.of("no hay mesas"), List.of("intenta reservar"), "ve un aviso")));

        String[] rows = csv.split("\r\n");
        assertThat(rows).hasSize(3);
        assertThat(rows[0]).isEqualTo("story_id,story_title,story_status,test_case,title,preconditions,steps,expected_result");
        assertThat(rows[1]).isEqualTo(STORY + ",Reservar una mesa,APPROVED,1,Camino feliz,hay mesas libres,reserva,recibe confirmación");
        assertThat(rows[2]).startsWith(STORY + ",Reservar una mesa,APPROVED,2,Sin mesas");
        assertThat(csv).endsWith("\r\n");
    }

    @Test
    @DisplayName("fields with commas, quotes and line breaks are quoted; several items go one per line in the field")
    void should_quote_special_fields() {
        String csv = TestCaseExporter.csv(List.of(testCase(1, "Pagar, \"con tarjeta\"",
                List.of("hay mesas", "hay saldo"), List.of("paga"), "recibe recibo")));

        assertThat(csv).contains("\"Pagar, \"\"con tarjeta\"\"\"").contains("\"hay mesas\nhay saldo\"");
    }

    @Test
    @DisplayName("a cell that could run as a spreadsheet formula is neutralized")
    void should_neutralize_formulas() {
        assertThat(TestCaseExporter.cell("=HYPERLINK(\"http://x\")")).isEqualTo("\"'=HYPERLINK(\"\"http://x\"\")\"");
        assertThat(TestCaseExporter.cell("+1")).isEqualTo("'+1");
        assertThat(TestCaseExporter.cell("-2+3")).isEqualTo("'-2+3");
        assertThat(TestCaseExporter.cell("@SUM(A1)")).isEqualTo("'@SUM(A1)");
        assertThat(TestCaseExporter.cell("normal")).isEqualTo("normal");
        assertThat(TestCaseExporter.cell("")).isEmpty();
        assertThat(TestCaseExporter.cell(null)).isEmpty();
    }

    @Test
    @DisplayName("the Markdown groups the cases under their story, with numbered steps, in the chosen language")
    void should_write_markdown_grouped_by_story() {
        List<TestCase> cases = List.of(
                testCase(1, "Camino feliz", List.of("hay mesas libres"), List.of("abre", "elige"), "confirmación"),
                testCase(2, "Sin mesas", List.of("no hay mesas"), List.of("intenta"), "aviso"));

        String spanish = TestCaseExporter.markdown("Reservas", cases, Language.ES,
                Instant.parse("2026-11-29T15:00:00Z"));
        String english = TestCaseExporter.markdown("Reservas", cases, Language.EN,
                Instant.parse("2026-11-29T15:00:00Z"));

        assertThat(spanish).startsWith("# Casos de prueba - Reservas")
                .contains("Generado el 2026-11-29", "punto de partida")
                .contains("## Reservar una mesa", "### Caso 1: Camino feliz", "### Caso 2: Sin mesas")
                .contains("- hay mesas libres", "1. abre", "2. elige", "**Resultado esperado**");
        assertThat(spanish.split("## Reservar una mesa", -1)).hasSize(2);
        assertThat(english).startsWith("# Test cases - Reservas").contains("### Case 1: Camino feliz", "**Steps**");
    }

    @Test
    @DisplayName("line breaks in a title cannot break the Markdown structure")
    void should_keep_markdown_lines_intact() {
        String md = TestCaseExporter.markdown("P", List.of(testCase(1, "Una\n# inyectado", List.of("a"), List.of("b"),
                "c")), Language.ES, Instant.parse("2026-11-29T15:00:00Z"));

        assertThat(md).contains("### Caso 1: Una # inyectado").doesNotContain("\n# inyectado");
    }
}
