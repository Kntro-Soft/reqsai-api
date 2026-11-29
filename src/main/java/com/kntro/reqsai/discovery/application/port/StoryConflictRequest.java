package com.kntro.reqsai.discovery.application.port;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * What the model is given to compare one story with the stories of its backlog most like it.
 *
 * @param story      the story under review
 * @param candidates the most similar stories of the project, nearest first (at most 5)
 * @param context    the project's description, domain and glossary, or {@code null}
 */
public record StoryConflictRequest(
        StoryDraft story,
        List<Candidate> candidates,
        @Nullable GenerationContext context
) {

    public StoryConflictRequest {
        candidates = candidates == null ? List.of() : List.copyOf(candidates);
    }

    /** A story of the backlog to compare with: the model refers to it by its position, from 1. */
    public record Candidate(UUID id, StoryDraft story, double similarity) {
    }
}
