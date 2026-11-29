package com.kntro.reqsai.discovery.interfaces.rest.mappers.response;

import com.kntro.reqsai.discovery.application.handler.StoryEstimate;
import com.kntro.reqsai.discovery.interfaces.rest.dto.response.StoryEstimateResponse;

public final class StoryEstimateResponseMapper {

    private StoryEstimateResponseMapper() {
    }

    public static StoryEstimateResponse toResponse(StoryEstimate estimate) {
        return new StoryEstimateResponse(estimate.storyId(), estimate.suggestedPoints(), estimate.reason(),
                estimate.confidence().name(),
                estimate.similarStories().stream()
                        .map(r -> new StoryEstimateResponse.SimilarStoryResponse(r.id(), r.title(), r.points(),
                                r.similarity()))
                        .toList(),
                estimate.splitRecommended());
    }
}
