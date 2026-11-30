package com.kntro.reqsai.discovery.interfaces.rest.mappers.response;

import com.kntro.reqsai.discovery.application.handler.StoryConflicts;
import com.kntro.reqsai.discovery.interfaces.rest.dto.response.StoryConflictsResponse;

public final class StoryConflictsResponseMapper {

    private StoryConflictsResponseMapper() {
    }

    public static StoryConflictsResponse toResponse(StoryConflicts result) {
        return new StoryConflictsResponse(result.storyId(), result.compared(), result.items().stream()
                .map(i -> new StoryConflictsResponse.ConflictItemResponse(i.storyId(), i.title(), i.relation().name(),
                        i.explanation(), i.similarity()))
                .toList());
    }
}
