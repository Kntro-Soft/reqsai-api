package com.kntro.reqsai.discovery.application.port;

/**
 * Output port for the AI that classifies how a story relates to the stories most like it (F3): duplicate,
 * contradictory, complementary or unrelated. It only classifies: nothing it returns is stored and the analyst
 * decides what to do. Like the other AI ports, an implementation follows {@code reqsai.ai.generation.provider}.
 */
public interface StoryConflictPort {

    /** Returns {@code true} if the underlying AI model is configured and reachable. */
    boolean isAvailable();

    /**
     * Classifies each candidate against the story, in one call.
     *
     * @throws UnparseableGenerationException when the model replied with something that is not the contract
     */
    StoryConflictResult classify(StoryConflictRequest request);
}
