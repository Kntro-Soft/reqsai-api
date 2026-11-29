package com.kntro.reqsai.discovery.infrastructure.document;

import com.kntro.reqsai.discovery.application.port.RequirementsDocument;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument.Criterion;
import com.kntro.reqsai.discovery.application.port.RequirementsDocument.Story;

import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The text pieces both renderers write, so the Word and the PDF say the same thing. */
final class DocumentText {

    private DocumentText() {
    }

    static Locale localeOf(RequirementsDocument document) {
        return document.language() == RequirementsDocument.Language.EN ? Locale.ENGLISH : Locale.forLanguageTag("es");
    }

    static String generatedOn(RequirementsDocument document) {
        return DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(localeOf(document))
                .withZone(ZoneOffset.UTC).format(document.generatedAt());
    }

    /** "Como X, quiero Y, para Z" with the labels of the document. */
    static String statement(Story story, RequirementsDocument.Labels labels) {
        return "%s %s, %s %s, %s %s".formatted(labels.asA(), story.role(), labels.iWant(),
                story.action(), labels.soThat(), story.benefit());
    }

    /** The one-line facts of a story: priority, points and quality score, when known. */
    static String facts(Story story, RequirementsDocument.Labels labels, RequirementsDocument.Language language) {
        List<String> facts = new ArrayList<>();
        facts.add(labels.priority() + ": " + labels.priorityName(story.priority(), language));
        if (story.storyPoints() != null) {
            facts.add(labels.points() + ": " + story.storyPoints());
        }
        if (story.qualityScore() != null) {
            facts.add(labels.quality() + ": " + story.qualityScore() + "/100");
        }
        return String.join("  |  ", facts);
    }

    /** The heading of a criterion: its scenario label, or a number when it has none. */
    static String criterionTitle(Criterion criterion, int index, RequirementsDocument.Labels labels) {
        return criterion.scenario() == null || criterion.scenario().isBlank()
                ? labels.scenario() + " " + index
                : labels.scenario() + " " + index + ": " + criterion.scenario();
    }
}
