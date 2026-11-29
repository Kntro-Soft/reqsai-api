package com.kntro.reqsai.discovery.interfaces.rest.mappers.response;

import com.kntro.reqsai.discovery.application.handler.StoryTestCases;
import com.kntro.reqsai.discovery.interfaces.rest.dto.response.StoryTestCasesResponse;

public final class StoryTestCasesResponseMapper {

    private StoryTestCasesResponseMapper() {
    }

    public static StoryTestCasesResponse toResponse(StoryTestCases result) {
        return new StoryTestCasesResponse(result.storyId(), result.storyTitle(), result.cases().stream()
                .map(c -> new StoryTestCasesResponse.TestCaseResponse(c.criterionId(), c.number(), c.title(),
                        c.preconditions(), c.steps(), c.expectedResult()))
                .toList());
    }
}
