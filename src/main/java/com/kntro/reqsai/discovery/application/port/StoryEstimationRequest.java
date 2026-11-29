package com.kntro.reqsai.discovery.application.port;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * What the model is given to estimate one story.
 *
 * @param story      the story as it is now
 * @param references similar stories of the project that already have points, nearest first (empty when none)
 * @param context    the project's description, domain, technical profile and constraints, or {@code null}
 */
public record StoryEstimationRequest(
        StoryDraft story,
        List<Reference> references,
        @Nullable GenerationContext context
) {

    public StoryEstimationRequest {
        references = references == null ? List.of() : List.copyOf(references);
    }

    /** A story already estimated, to calibrate against: what it is, how many points it got and how alike it is. */
    public record Reference(UUID id, String title, String role, String action, int points, double similarity) {
    }
}
