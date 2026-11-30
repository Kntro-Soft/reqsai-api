package com.kntro.reqsai.discovery.application.service;

import com.kntro.reqsai.discovery.application.port.RequirementsDocument;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument.Language;
import com.kntro.reqsai.discovery.domain.model.Priority;
import com.kntro.reqsai.discovery.domain.model.QualityCharacteristic;
import com.kntro.reqsai.discovery.domain.model.QualityFinding;
import com.kntro.reqsai.discovery.domain.model.StoryQualityAssessment;
import com.kntro.reqsai.discovery.domain.model.UserStory;
import com.kntro.reqsai.workspace.api.GlossaryTermSnapshot;
import com.kntro.reqsai.workspace.api.ProjectSnapshot;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Application: Requirements document assembler")
class RequirementsDocumentAssemblerTest {

    private static final Instant NOW = Instant.parse("2026-11-29T15:00:00Z");

    private static ProjectSnapshot project() {
        return new ProjectSnapshot(UUID.randomUUID(), "Reservas de mesas", "Reservas en línea", List.of("Java"),
                List.of(), List.of(), List.of(), null, "Gastronomía", List.of("Debe funcionar sin conexión"),
                List.of(new GlossaryTermSnapshot("Comensal", "Persona que reserva")));
    }

    private static UserStory story(String title, Priority priority) {
        UserStory story = new UserStory(UUID.randomUUID(), UUID.randomUUID(), title, "comensal",
                "reservar una mesa", "no llamar por teléfono", priority, 3);
        story.addAcceptanceCriterion("Camino feliz", "hay mesas libres", "el comensal reserva", "recibe confirmación");
        return story;
    }

    private static StoryQualityAssessment quality(UserStory story) {
        List<QualityFinding> findings = new ArrayList<>();
        for (QualityCharacteristic characteristic : QualityCharacteristic.values()) {
            findings.add(QualityFinding.met(characteristic, "ok"));
        }
        return StoryQualityAssessment.evaluate(story.getId(), findings, NOW);
    }

    @Test
    @DisplayName("groups the stories by priority, most urgent first, and numbers them in the order they appear")
    void should_group_by_priority_and_number_the_stories() {
        UserStory low = story("Exportar a PDF", Priority.LOW);
        UserStory critical = story("Reservar una mesa", Priority.CRITICAL);
        UserStory highA = story("Pagar la reserva", Priority.HIGH);
        UserStory highB = story("Cancelar la reserva", Priority.HIGH);

        RequirementsDocument document = RequirementsDocumentAssembler.assemble(project(),
                List.of(low, highA, critical, highB), 4, Map.of(), false, Language.ES, NOW);

        assertThat(document.sections()).extracting(RequirementsDocument.Section::priority)
                .containsExactly(Priority.CRITICAL, Priority.HIGH, Priority.LOW);
        assertThat(document.sections().stream().flatMap(s -> s.stories().stream()).map(RequirementsDocument.Story::code))
                .containsExactly("HU-001", "HU-002", "HU-003", "HU-004");
        assertThat(document.sections().getFirst().stories().getFirst().title()).isEqualTo("Reservar una mesa");
        assertThat(document.storyCount()).isEqualTo(4);
        assertThat(document.truncated()).isFalse();
    }

    @Test
    @DisplayName("each story carries its criteria and quality score; one never assessed has no score")
    void should_carry_criteria_and_quality() {
        UserStory assessed = story("Reservar una mesa", Priority.HIGH);
        UserStory unassessed = story("Pagar la reserva", Priority.HIGH);

        RequirementsDocument document = RequirementsDocumentAssembler.assemble(project(), List.of(assessed, unassessed),
                2, Map.of(assessed.getId(), quality(assessed)), false, Language.ES, NOW);

        List<RequirementsDocument.Story> stories = document.sections().getFirst().stories();
        RequirementsDocument.Story first = stories.stream().filter(s -> s.title().equals("Reservar una mesa")).findFirst().orElseThrow();
        RequirementsDocument.Story second = stories.stream().filter(s -> s.title().equals("Pagar la reserva")).findFirst().orElseThrow();
        assertThat(first.qualityScore()).isEqualTo(100);
        assertThat(first.criteria()).hasSize(1);
        assertThat(first.criteria().getFirst().given()).isEqualTo("hay mesas libres");
        assertThat(second.qualityScore()).isNull();
    }

    @Test
    @DisplayName("quotes of the meetings are included only when asked for, without repeating and up to the limit")
    void should_include_sources_only_when_asked() {
        UserStory withSources = story("Reservar una mesa", Priority.HIGH);
        UUID session = UUID.randomUUID();
        withSources.recordOrigin(session, 1, "quiero reservar una mesa en línea", null);
        for (int i = 0; i < 8; i++) {
            withSources.recordOrigin(session, 2 + i, "otra frase número " + i + " de la reunión", null);
        }
        withSources.recordOrigin(session, 1, "quiero reservar una mesa en línea", null);

        RequirementsDocument without = RequirementsDocumentAssembler.assemble(project(), List.of(withSources), 1,
                Map.of(), false, Language.ES, NOW);
        RequirementsDocument with = RequirementsDocumentAssembler.assemble(project(), List.of(withSources), 1,
                Map.of(), true, Language.ES, NOW);

        assertThat(without.sections().getFirst().stories().getFirst().sources()).isEmpty();
        assertThat(with.includesSources()).isTrue();
        assertThat(with.sections().getFirst().stories().getFirst().sources())
                .hasSize(RequirementsDocumentAssembler.MAX_SOURCES)
                .startsWith("quiero reservar una mesa en línea")
                .doesNotHaveDuplicates();
    }

    @Test
    @DisplayName("carries the project profile: description, domain, constraints, glossary and a date-based version")
    void should_carry_the_project_profile() {
        RequirementsDocument document = RequirementsDocumentAssembler.assemble(project(),
                List.of(story("Reservar una mesa", Priority.HIGH)), 1, Map.of(), false, Language.ES, NOW);

        assertThat(document.projectName()).isEqualTo("Reservas de mesas");
        assertThat(document.domain()).isEqualTo("Gastronomía");
        assertThat(document.constraints()).containsExactly("Debe funcionar sin conexión");
        assertThat(document.glossary()).extracting(RequirementsDocument.GlossaryTerm::term).containsExactly("Comensal");
        assertThat(document.version()).isEqualTo("2026.11.29");
    }

    @Test
    @DisplayName("English documents number their stories US-001 and say so when the project has more approved stories than the document carries")
    void should_number_in_english_and_flag_truncation() {
        RequirementsDocument document = RequirementsDocumentAssembler.assemble(project(),
                List.of(story("Reservar una mesa", Priority.HIGH)), 1_500, Map.of(), false, Language.EN, NOW);

        assertThat(document.sections().getFirst().stories().getFirst().code()).isEqualTo("US-001");
        assertThat(document.truncated()).isTrue();
        assertThat(document.totalApproved()).isEqualTo(1_500);
        assertThat(RequirementsDocument.Language.parse("en-US")).isEqualTo(Language.EN);
        assertThat(RequirementsDocument.Language.parse("es-PE")).isEqualTo(Language.ES);
        assertThat(RequirementsDocument.Language.parse(null)).isEqualTo(Language.ES);
    }

    @Test
    @DisplayName("a project's blank description and domain are left out")
    void should_leave_out_blank_profile_fields() {
        ProjectSnapshot blank = new ProjectSnapshot(UUID.randomUUID(), "P", "  ", List.of(), List.of(), List.of(),
                List.of(), null, "", List.of(), List.of());

        RequirementsDocument document = RequirementsDocumentAssembler.assemble(blank,
                List.of(story("Reservar una mesa", Priority.HIGH)), 1, Map.of(), false, Language.ES, NOW);

        assertThat(document.description()).isNull();
        assertThat(document.domain()).isNull();
    }

    @Test
    @DisplayName("the standard template carries no outline; the ISO one does")
    void should_carry_an_outline_only_in_the_iso_template() {
        UserStory a = story("Reservar una mesa", Priority.HIGH);

        RequirementsDocument standard = RequirementsDocumentAssembler.assemble(project(), List.of(a), 1, Map.of(),
                false, Language.ES, NOW);
        RequirementsDocument iso = RequirementsDocumentAssembler.assemble(project(), List.of(a), 1, Map.of(), false,
                Language.ES, NOW, RequirementsDocument.Template.ISO_29148);

        assertThat(standard.template()).isEqualTo(RequirementsDocument.Template.STANDARD);
        assertThat(standard.outline()).isEmpty();
        assertThat(iso.template()).isEqualTo(RequirementsDocument.Template.ISO_29148);
        assertThat(iso.outline()).isNotEmpty();
    }

    @Test
    @DisplayName("the ISO outline has the numbered sections of ISO/IEC/IEEE 29148 in order, with the data of the project")
    void should_lay_the_iso_sections_out_in_order() {
        UserStory a = story("Reservar una mesa", Priority.CRITICAL);
        UserStory b = story("Cancelar la reserva", Priority.HIGH);

        RequirementsDocument iso = RequirementsDocumentAssembler.assemble(project(), List.of(b, a), 2, Map.of(), true,
                Language.ES, NOW, RequirementsDocument.Template.ISO_29148);

        List<RequirementsDocument.Block.Heading> headings = iso.outline().stream()
                .filter(RequirementsDocument.Block.Heading.class::isInstance)
                .map(RequirementsDocument.Block.Heading.class::cast).toList();
        assertThat(headings).extracting(h -> h.number() + " " + h.text()).containsExactly(" Contenido",
                "1 Introducción", "1.1 Propósito", "1.2 Alcance", "1.3 Definiciones, siglas y abreviaturas",
                "1.4 Referencias", "2 Descripción general", "2.1 Perspectiva del producto", "2.2 Restricciones",
                "2.3 Supuestos y dependencias", "3 Requisitos específicos", "3.1 Requisitos funcionales",
                "3.2 Requisitos no funcionales", "4 Verificación y trazabilidad");
        assertThat(iso.outline()).anySatisfy(block -> assertThat(block)
                .isEqualTo(new RequirementsDocument.Block.Term("Comensal", "Persona que reserva")));
        assertThat(iso.outline()).anySatisfy(block -> assertThat(block)
                .isEqualTo(new RequirementsDocument.Block.Bullet("Debe funcionar sin conexión")));
        assertThat(iso.outline().stream().filter(RequirementsDocument.Block.Requirement.class::isInstance)
                .map(RequirementsDocument.Block.Requirement.class::cast))
                .extracting(r -> r.number() + " " + r.story().code())
                .containsExactly("3.1.1 HU-001", "3.1.2 HU-002");
    }

    @Test
    @DisplayName("what the project does not record is said so, not invented, and the outline follows the language")
    void should_say_what_is_missing_and_follow_the_language() {
        ProjectSnapshot bare = new ProjectSnapshot(UUID.randomUUID(), "Table booking", null, List.of(), List.of(),
                List.of(), List.of(), null, null, List.of(), List.of());

        RequirementsDocument iso = RequirementsDocumentAssembler.assemble(bare, List.of(story("Book", Priority.LOW)), 1,
                Map.of(), false, Language.EN, NOW, RequirementsDocument.Template.ISO_29148);

        assertThat(iso.outline()).anySatisfy(block -> assertThat(block)
                .isEqualTo(new RequirementsDocument.Block.Paragraph("The project defines no terms.", true)));
        assertThat(iso.outline()).anySatisfy(block -> assertThat(block)
                .isEqualTo(new RequirementsDocument.Block.Paragraph("The project records no constraints.", true)));
        assertThat(iso.outline()).anySatisfy(block -> assertThat(block).isEqualTo(
                new RequirementsDocument.Block.Heading(2, "3.2", "Non-functional requirements")));
    }

    @Test
    @DisplayName("the template parameter accepts iso29148 in any case and falls back to the standard one")
    void should_parse_the_template() {
        assertThat(RequirementsDocument.Template.parse("iso29148")).isEqualTo(RequirementsDocument.Template.ISO_29148);
        assertThat(RequirementsDocument.Template.parse("ISO-29148")).isEqualTo(RequirementsDocument.Template.ISO_29148);
        assertThat(RequirementsDocument.Template.parse("standard")).isEqualTo(RequirementsDocument.Template.STANDARD);
        assertThat(RequirementsDocument.Template.parse(null)).isEqualTo(RequirementsDocument.Template.STANDARD);
        assertThat(RequirementsDocument.Template.parse("whatever")).isEqualTo(RequirementsDocument.Template.STANDARD);
    }
}
