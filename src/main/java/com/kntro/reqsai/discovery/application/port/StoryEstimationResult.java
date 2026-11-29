package com.kntro.reqsai.discovery.application.port;

import org.jspecify.annotations.Nullable;

/**
 * What the model suggests for a story.
 *
 * @param suggestedPoints a value of the team's scale (checked by the use case, not trusted from the model)
 * @param reason          why, in a sentence or two, in the language of the story
 * @param confidence      how sure the model is; {@code null} when it did not say
 */
public record StoryEstimationResult(int suggestedPoints, String reason, @Nullable Confidence confidence) {

    /** How much the estimate can be trusted. */
    public enum Confidence {
        LOW, MEDIUM, HIGH
    }
}
