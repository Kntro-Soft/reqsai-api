package com.kntro.reqsai.discovery.application.handler;

import com.kntro.reqsai.discovery.application.port.StoryEstimationResult;

import java.util.List;
import java.util.UUID;

/**
 * The estimate the AI suggests for a story (F2): a value of the team's scale with the reason, how much it can be
 * trusted and the similar stories already estimated that it was calibrated against. Nothing here is stored.
 *
 * @param splitRecommended true when the suggestion is large enough that the story should be split first
 */
public record StoryEstimate(
        UUID storyId,
        int suggestedPoints,
        String reason,
        StoryEstimationResult.Confidence confidence,
        List<Reference> similarStories,
        boolean splitRecommended
) {

    public StoryEstimate {
        similarStories = List.copyOf(similarStories);
    }

    /** A story already estimated that the suggestion was calibrated against. */
    public record Reference(UUID id, String title, int points, double similarity) {
    }
}
