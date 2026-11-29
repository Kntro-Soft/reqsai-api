package com.kntro.reqsai.discovery.application.port;

import com.kntro.reqsai.discovery.domain.model.Priority;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;

/**
 * The requirements document of a project as a plain value (F1): what an adapter renders to Word or PDF. The
 * stories are the approved ones, grouped by priority, each with its acceptance criteria, quality score and,
 * when asked for, the quotes of the meetings it comes from. Texts are the stories' own words; the labels of
 * the document come from {@link Labels}.
 */
public record RequirementsDocument(
        String projectName,
        @Nullable String description,
        @Nullable String domain,
        Instant generatedAt,
        String version,
        Language language,
        boolean includesSources,
        int totalApproved,
        List<String> constraints,
        List<GlossaryTerm> glossary,
        List<Section> sections
) {

    public RequirementsDocument {
        constraints = constraints == null ? List.of() : List.copyOf(constraints);
        glossary = glossary == null ? List.of() : List.copyOf(glossary);
        sections = sections == null ? List.of() : List.copyOf(sections);
    }

    /** The language the fixed texts of the document are written in. */
    public enum Language {
        ES, EN;

        public static Language parse(@Nullable String value) {
            return value != null && value.strip().toLowerCase(java.util.Locale.ROOT).startsWith("en") ? EN : ES;
        }
    }

    /** Stories of one priority, in the order they appear. */
    public record Section(Priority priority, List<Story> stories) {

        public Section {
            stories = List.copyOf(stories);
        }
    }

    public record Story(
            String code,
            String title,
            String role,
            String action,
            String benefit,
            Priority priority,
            @Nullable Integer storyPoints,
            @Nullable Integer qualityScore,
            List<Criterion> criteria,
            List<String> sources
    ) {

        public Story {
            criteria = criteria == null ? List.of() : List.copyOf(criteria);
            sources = sources == null ? List.of() : List.copyOf(sources);
        }
    }

    public record Criterion(@Nullable String scenario, String given, String when, String then) {
    }

    public record GlossaryTerm(String term, String definition) {
    }

    /** How many stories the document carries. */
    public int storyCount() {
        return sections.stream().mapToInt(s -> s.stories().size()).sum();
    }

    /** Whether the project had more approved stories than the document carries. */
    public boolean truncated() {
        return totalApproved > storyCount();
    }

    /** The fixed texts of the document, in its language. */
    public record Labels(
            String documentTitle, String version, String generated, String domain, String description,
            String contents, String projectContext, String constraints, String glossary, String stories,
            String summary, String asA, String iWant, String soThat, String priority, String points,
            String quality, String criteria, String scenario, String given, String when, String then,
            String sources, String noCriteria, String storiesIncluded, String truncatedNote, String page
    ) {

        public static Labels of(Language language) {
            return language == Language.EN
                    ? new Labels("Requirements document", "Version", "Generated", "Domain", "Description",
                    "Contents", "Project context", "Constraints", "Glossary", "Approved stories",
                    "stories", "As a", "I want", "so that", "Priority", "Points", "Quality",
                    "Acceptance criteria", "Scenario", "Given", "When", "Then", "Meeting origin",
                    "No acceptance criteria yet.", "Approved stories included",
                    "The project has more approved stories; only the first %d are included.", "Page")
                    : new Labels("Documento de requisitos", "Versión", "Generado", "Dominio", "Descripción",
                    "Contenido", "Contexto del proyecto", "Restricciones", "Glosario", "Historias aprobadas",
                    "historias", "Como", "quiero", "para", "Prioridad", "Puntos",
                    "Calidad", "Criterios de aceptación", "Escenario", "Dado", "Cuando", "Entonces",
                    "Origen en la reunión", "Aún sin criterios de aceptación.", "Historias aprobadas incluidas",
                    "El proyecto tiene más historias aprobadas; solo se incluyen las primeras %d.", "Página");
        }

        /** The name of a priority in the document's language. */
        public String priorityName(Priority value, Language language) {
            return switch (value) {
                case CRITICAL -> language == Language.EN ? "Critical" : "Crítica";
                case HIGH -> language == Language.EN ? "High" : "Alta";
                case MEDIUM -> language == Language.EN ? "Medium" : "Media";
                case LOW -> language == Language.EN ? "Low" : "Baja";
            };
        }
    }
}
