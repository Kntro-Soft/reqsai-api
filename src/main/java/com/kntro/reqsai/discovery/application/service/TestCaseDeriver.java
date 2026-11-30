package com.kntro.reqsai.discovery.application.service;

import com.kntro.reqsai.discovery.domain.model.AcceptanceCriterion;
import com.kntro.reqsai.discovery.domain.model.UserStory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Derives test cases from the acceptance criteria of a story (F6), by rules and without AI: one case per
 * criterion. The scenario becomes the title (or, with no scenario, the story title and the criterion's number);
 * "Given" the preconditions, "When" the steps and "Then" the expected result. A "Given" or "When" written as
 * several lines or separated by semicolons becomes several items; everything is trimmed and blank space collapsed.
 * A very long text is kept whole except the title, which is cut to {@link #TITLE_MAX} characters.
 */
public final class TestCaseDeriver {

    /** Longest title of a test case; a longer scenario is cut with an ellipsis. */
    public static final int TITLE_MAX = 200;

    private static final Pattern ITEM_SEPARATOR = Pattern.compile("[\\r\\n;]+");
    private static final Pattern BLANKS = Pattern.compile("\\s+");

    private TestCaseDeriver() {
        throw new UnsupportedOperationException("Utility class - do not instantiate");
    }

    /** One test case per acceptance criterion of the story, in the order the criteria were written. */
    public static List<TestCase> derive(UserStory story) {
        List<AcceptanceCriterion> criteria = story.getAcceptanceCriteria().stream()
                .sorted(Comparator.comparing(AcceptanceCriterion::getCreatedAt,
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(AcceptanceCriterion::getId))
                .toList();
        List<TestCase> cases = new ArrayList<>();
        int number = 1;
        for (AcceptanceCriterion criterion : criteria) {
            cases.add(new TestCase(story.getId(), story.getTitle(), story.getStatus(), criterion.getId(), number,
                    titleOf(story, criterion, number), items(criterion.getGiven()), items(criterion.getWhen()),
                    normalize(criterion.getThen())));
            number++;
        }
        return cases;
    }

    private static String titleOf(UserStory story, AcceptanceCriterion criterion, int number) {
        String scenario = criterion.getScenario() == null ? "" : normalize(criterion.getScenario());
        String title = scenario.isEmpty() ? "%s (#%d)".formatted(normalize(story.getTitle()), number) : scenario;
        return title.length() <= TITLE_MAX ? title : title.substring(0, TITLE_MAX - 3).stripTrailing() + "...";
    }

    /** The text as a list: one item per line or per semicolon, each trimmed; never empty. */
    static List<String> items(String text) {
        List<String> items = new ArrayList<>();
        for (String part : ITEM_SEPARATOR.split(text == null ? "" : text)) {
            String item = normalize(part);
            if (!item.isEmpty()) {
                items.add(item);
            }
        }
        return items.isEmpty() ? List.of(normalize(text)) : items;
    }

    private static String normalize(String text) {
        return text == null ? "" : BLANKS.matcher(text).replaceAll(" ").strip();
    }
}
