package com.kntro.reqsai.discovery.application.port;

/**
 * Output port for the AI that suggests the story points of a story (F2). It only suggests: nothing it returns is
 * stored, and applying a value is the analyst's own edit of the story. Like the other AI ports, an implementation
 * follows {@code reqsai.ai.generation.provider}.
 */
public interface StoryEstimationPort {

    /** Returns {@code true} if the underlying AI model is configured and reachable. */
    boolean isAvailable();

    /**
     * Suggests the points of the story, calibrated against the similar stories already estimated.
     *
     * @throws UnparseableGenerationException when the model replied with something that is not the contract
     */
    StoryEstimationResult estimate(StoryEstimationRequest request);
}
