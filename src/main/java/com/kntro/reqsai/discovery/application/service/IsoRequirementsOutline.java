package com.kntro.reqsai.discovery.application.service;

import com.kntro.reqsai.discovery.application.port.RequirementsDocument;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument.Block;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument.Language;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument.Story;

import java.util.ArrayList;
import java.util.List;

/**
 * Lays the data of a {@link RequirementsDocument} out in the sections of ISO/IEC/IEEE 29148 (a software
 * requirements specification): 1 introduction, 2 overall description, 3 specific requirements and 4 verification and
 * traceability, numbered. Nothing new is asked of the project: its description becomes the purpose, its glossary the
 * definitions, its constraints the restrictions, the approved stories the functional requirements (the acceptance
 * criteria are how each is verified) and their meeting quotes the traceability. What the project does not record
 * (non-functional requirements apart from the constraints, assumptions) is said so, never invented. Pure.
 */
public final class IsoRequirementsOutline {

    private static final String STANDARD_NAME = "ISO/IEC/IEEE 29148:2018, Systems and software engineering — "
            + "Life cycle processes — Requirements engineering.";

    private IsoRequirementsOutline() {
        throw new UnsupportedOperationException("Utility class - do not instantiate");
    }

    /** The contents list, then the numbered sections; {@code document} is the one the outline is for. */
    public static List<Block> build(RequirementsDocument document) {
        Text t = new Text(document.language());
        List<Block> body = new ArrayList<>();

        body.add(h(1, "1", t.of("Introducción", "Introduction")));
        body.add(h(2, "1.1", t.of("Propósito", "Purpose")));
        if (document.description() != null) {
            body.add(new Block.Paragraph(document.description(), false));
        }
        body.add(new Block.Paragraph(t.of(
                "Este documento especifica los requisitos aprobados de «%s» con la estructura de ISO/IEC/IEEE 29148.",
                "This document specifies the approved requirements of \"%s\" with the structure of ISO/IEC/IEEE 29148.")
                .formatted(document.projectName()), false));
        body.add(h(2, "1.2", t.of("Alcance", "Scope")));
        body.add(new Block.Paragraph(scope(document, t), false));
        if (document.truncated()) {
            body.add(new Block.Paragraph(t.of(
                    "El proyecto tiene más historias aprobadas; solo se incluyen las primeras %d.",
                    "The project has more approved stories; only the first %d are included.")
                    .formatted(document.storyCount()), true));
        }
        body.add(h(2, "1.3", t.of("Definiciones, siglas y abreviaturas", "Definitions, acronyms and abbreviations")));
        if (document.glossary().isEmpty()) {
            body.add(new Block.Paragraph(t.of("El proyecto no define términos.", "The project defines no terms."),
                    true));
        }
        document.glossary().forEach(g -> body.add(new Block.Term(g.term(), g.definition())));
        body.add(h(2, "1.4", t.of("Referencias", "References")));
        body.add(new Block.Bullet(STANDARD_NAME));
        body.add(new Block.Bullet(t.of(
                "Reuniones de descubrimiento con el cliente, de donde sale cada requisito.",
                "Discovery meetings with the client, where each requirement comes from.")));

        body.add(h(1, "2", t.of("Descripción general", "Overall description")));
        body.add(h(2, "2.1", t.of("Perspectiva del producto", "Product perspective")));
        body.add(new Block.Paragraph(perspective(document, t), false));
        body.add(h(2, "2.2", t.of("Restricciones", "Constraints")));
        if (document.constraints().isEmpty()) {
            body.add(new Block.Paragraph(t.of("El proyecto no registra restricciones.",
                    "The project records no constraints."), true));
        }
        document.constraints().forEach(c -> body.add(new Block.Bullet(c)));
        body.add(h(2, "2.3", t.of("Supuestos y dependencias", "Assumptions and dependencies")));
        body.add(new Block.Paragraph(t.of("El proyecto no registra supuestos ni dependencias.",
                "The project records no assumptions or dependencies."), true));

        body.add(h(1, "3", t.of("Requisitos específicos", "Specific requirements")));
        body.add(h(2, "3.1", t.of("Requisitos funcionales", "Functional requirements")));
        body.add(new Block.Paragraph(t.of(
                "Cada requisito es una historia de usuario aprobada, ordenada por prioridad. Sus criterios de "
                        + "aceptación son la forma de verificarlo.",
                "Each requirement is an approved user story, ordered by priority. Its acceptance criteria are how "
                        + "it is verified."), false));
        int number = 1;
        List<Story> stories = new ArrayList<>();
        for (RequirementsDocument.Section section : document.sections()) {
            for (Story story : section.stories()) {
                body.add(new Block.Requirement("3.1." + number++, story));
                stories.add(story);
            }
        }
        body.add(h(2, "3.2", t.of("Requisitos no funcionales", "Non-functional requirements")));
        body.add(new Block.Paragraph(t.of(
                "Aplican las restricciones de la sección 2.2. El proyecto no registra otros requisitos no funcionales.",
                "The constraints of section 2.2 apply. The project records no other non-functional requirements."),
                true));

        body.add(h(1, "4", t.of("Verificación y trazabilidad", "Verification and traceability")));
        body.add(new Block.Paragraph(t.of(
                "Cada requisito se verifica con sus criterios de aceptación (sección 3.1)%s.",
                "Each requirement is verified with its acceptance criteria (section 3.1)%s.")
                .formatted(document.includesSources()
                        ? t.of(" y se traza a las citas de la reunión de la que sale",
                                " and traced to the quotes of the meeting it comes from")
                        : ""), false));
        int index = 1;
        for (Story story : stories) {
            body.add(new Block.Entry(1, trace(document, t, "3.1." + index++, story)));
        }

        List<Block> outline = new ArrayList<>();
        outline.add(new Block.Heading(1, "", t.of("Contenido", "Contents")));
        body.stream().filter(b -> b instanceof Block.Heading).map(b -> (Block.Heading) b)
                .forEach(hd -> outline.add(new Block.Entry(hd.level() - 1, hd.number() + "  " + hd.text())));
        outline.add(new Block.PageBreak());
        outline.addAll(body);
        return outline;
    }

    private static Block.Heading h(int level, String number, String text) {
        return new Block.Heading(level, number, text);
    }

    private static String scope(RequirementsDocument document, Text t) {
        String domain = document.domain() == null ? "" : t.of(" del dominio «%s»", " in the \"%s\" domain")
                .formatted(document.domain());
        return t.of("Incluye %d requisitos funcionales aprobados por el equipo%s.",
                "It includes %d functional requirements approved by the team%s.")
                .formatted(document.storyCount(), domain);
    }

    private static String perspective(RequirementsDocument document, Text t) {
        String domain = document.domain() == null ? "" : t.of(", del dominio «%s»", ", in the \"%s\" domain")
                .formatted(document.domain());
        return t.of("«%s»%s. Los requisitos de este documento salen de las reuniones de descubrimiento con el "
                + "cliente y de la revisión del equipo.",
                "\"%s\"%s. The requirements in this document come from the discovery meetings with the client and "
                        + "the review by the team.").formatted(document.projectName(), domain);
    }

    private static String trace(RequirementsDocument document, Text t, String number, Story story) {
        RequirementsDocument.Labels labels = RequirementsDocument.Labels.of(document.language());
        List<String> parts = new ArrayList<>();
        parts.add(number + "  " + story.code());
        parts.add(labels.priorityName(story.priority(), document.language()));
        int criteria = story.criteria().size();
        parts.add(criteria == 1 ? t.of("1 criterio", "1 criterion") : t.of("%d criterios", "%d criteria").formatted(criteria));
        if (story.qualityScore() != null) {
            parts.add(labels.quality() + " " + story.qualityScore() + "/100");
        }
        if (document.includesSources()) {
            int quotes = story.sources().size();
            parts.add(quotes == 1 ? t.of("1 cita", "1 quote") : t.of("%d citas", "%d quotes").formatted(quotes));
        }
        return String.join("  |  ", parts);
    }

    /** Picks the text of the document's language. */
    private record Text(Language language) {

        String of(String es, String en) {
            return language == Language.EN ? en : es;
        }
    }
}
