package com.kntro.reqsai.discovery.application.service;

import com.kntro.reqsai.discovery.domain.model.StoryStatus;

import java.util.List;
import java.util.UUID;

/**
 * A test case derived from one acceptance criterion of a story (F6): a starting point the team reviews, not a
 * stored record. {@code number} is the criterion's position in its story, from 1.
 *
 * @param criterionId    the acceptance criterion it comes from
 * @param title          the criterion's scenario, or the story title and its number when it has none
 * @param preconditions  what must hold first (the criterion's "Given")
 * @param steps          what is done (the criterion's "When")
 * @param expectedResult what must happen (the criterion's "Then")
 */
public record TestCase(
        UUID storyId,
        String storyTitle,
        StoryStatus storyStatus,
        UUID criterionId,
        int number,
        String title,
        List<String> preconditions,
        List<String> steps,
        String expectedResult
) {

    public TestCase {
        preconditions = List.copyOf(preconditions);
        steps = List.copyOf(steps);
    }
}
