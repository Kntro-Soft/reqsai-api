package com.kntro.reqsai.discovery.application.service;

import com.kntro.reqsai.discovery.application.port.RequirementsDocument;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument.Criterion;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument.GlossaryTerm;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument.Language;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument.Section;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument.Story;
import com.kntro.reqsai.discovery.domain.model.Priority;
import com.kntro.reqsai.discovery.domain.model.StoryQualityAssessment;
import com.kntro.reqsai.discovery.domain.model.StorySourceFragment;
import com.kntro.reqsai.discovery.domain.model.UserStory;
import com.kntro.reqsai.workspace.api.ProjectSnapshot;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Builds the {@link RequirementsDocument} of a project from its approved stories (F1): groups them by priority,
 * most urgent first and, inside a priority, oldest first; numbers them {@code HU-001} ({@code US-001} in English)
 * in the order they appear; and attaches each story's quality score and, when asked for, the quotes of the
 * meetings it comes from. Pure: it reads nothing, so the layout is unit-testable.
 */
public final class RequirementsDocumentAssembler {

    /** Most stories one document carries, to keep it (and the memory used to write it) bounded. */
    public static final int MAX_STORIES = 1_000;

    /** Most meeting quotes shown for one story. */
    public static final int MAX_SOURCES = 5;

    private static final DateTimeFormatter VERSION = DateTimeFormatter.ofPattern("yyyy.MM.dd").withZone(ZoneOffset.UTC);

    private RequirementsDocumentAssembler() {
        throw new UnsupportedOperationException("Utility class - do not instantiate");
    }

    /**
     * @param project       the project the document is about
     * @param approved      its approved stories, in any order
     * @param totalApproved how many approved stories the project has (may exceed {@code approved})
     * @param quality       the quality assessment of each story by id; a story without one has no score
     */
    public static RequirementsDocument assemble(ProjectSnapshot project, List<UserStory> approved, int totalApproved,
                                                Map<UUID, StoryQualityAssessment> quality, boolean includeSources,
                                                Language language, Instant generatedAt) {
        return assemble(project, approved, totalApproved, quality, includeSources, language, generatedAt,
                RequirementsDocument.Template.STANDARD);
    }

    /** As above, in the given template: the ISO one also carries the numbered outline of ISO/IEC/IEEE 29148. */
    public static RequirementsDocument assemble(ProjectSnapshot project, List<UserStory> approved, int totalApproved,
                                                Map<UUID, StoryQualityAssessment> quality, boolean includeSources,
                                                Language language, Instant generatedAt,
                                                RequirementsDocument.Template template) {
        Map<Priority, List<UserStory>> byPriority = new EnumMap<>(Priority.class);
        approved.stream()
                .sorted(Comparator.comparing(UserStory::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(UserStory::getId))
                .limit(MAX_STORIES)
                .forEach(story -> byPriority.computeIfAbsent(story.getPriority(), p -> new ArrayList<>()).add(story));

        String prefix = language == Language.EN ? "US" : "HU";
        List<Section> sections = new ArrayList<>();
        int number = 1;
        for (Priority priority : List.of(Priority.CRITICAL, Priority.HIGH, Priority.MEDIUM, Priority.LOW)) {
            List<UserStory> stories = byPriority.get(priority);
            if (stories == null) {
                continue;
            }
            List<Story> rendered = new ArrayList<>();
            for (UserStory story : stories) {
                rendered.add(toStory("%s-%03d".formatted(prefix, number++), story,
                        quality.get(story.getId()), includeSources));
            }
            sections.add(new Section(priority, rendered));
        }

        RequirementsDocument document = new RequirementsDocument(project.name(), blankToNull(project.description()),
                blankToNull(project.domain()), generatedAt, VERSION.format(generatedAt), language, includeSources,
                Math.max(totalApproved, approved.size()), project.constraints(),
                project.glossaryTerms().stream().map(t -> new GlossaryTerm(t.term(), t.definition())).toList(),
                sections);
        if (template != RequirementsDocument.Template.ISO_29148) {
            return document;
        }
        return new RequirementsDocument(document.projectName(), document.description(), document.domain(),
                document.generatedAt(), document.version(), document.language(), document.includesSources(),
                document.totalApproved(), document.constraints(), document.glossary(), document.sections(),
                RequirementsDocument.Template.ISO_29148, IsoRequirementsOutline.build(document));
    }

    private static Story toStory(String code, UserStory story, StoryQualityAssessment assessment,
                                 boolean includeSources) {
        List<Criterion> criteria = story.getAcceptanceCriteria().stream()
                .map(c -> new Criterion(c.getScenario(), c.getGiven(), c.getWhen(), c.getThen()))
                .toList();
        return new Story(code, story.getTitle(), story.getRole(), story.getAction(), story.getBenefit(),
                story.getPriority(), story.getStoryPoints(), assessment == null ? null : assessment.getScore(),
                criteria, includeSources ? sourcesOf(story) : List.of());
    }

    /** The distinct quotes of the meetings the story comes from; an older story has its origin quote only. */
    private static List<String> sourcesOf(UserStory story) {
        LinkedHashSet<String> quotes = new LinkedHashSet<>();
        for (StorySourceFragment fragment : story.getSourceFragments()) {
            quotes.add(fragment.getQuote());
        }
        if (quotes.isEmpty() && story.getOriginQuote() != null && !story.getOriginQuote().isBlank()) {
            quotes.add(story.getOriginQuote().strip());
        }
        return quotes.stream().limit(MAX_SOURCES).toList();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
