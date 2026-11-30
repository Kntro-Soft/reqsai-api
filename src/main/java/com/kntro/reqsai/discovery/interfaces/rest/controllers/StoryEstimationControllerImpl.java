package com.kntro.reqsai.discovery.interfaces.rest.controllers;

import com.kntro.reqsai.discovery.application.handler.EstimateStoryQueryHandler;
import com.kntro.reqsai.discovery.application.query.EstimateStoryQuery;
import com.kntro.reqsai.discovery.interfaces.rest.dto.response.StoryEstimateResponse;
import com.kntro.reqsai.discovery.interfaces.rest.mappers.response.StoryEstimateResponseMapper;
import com.kntro.reqsai.discovery.interfaces.rest.swagger.StoryEstimationController;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Implementation of the {@link StoryEstimationController} API contract. */
@RestController
@RequiredArgsConstructor
public class StoryEstimationControllerImpl implements StoryEstimationController {

    private final EstimateStoryQueryHandler estimateStory;

    @Override
    @PreAuthorize("@authz.projectPermission(#projectId, 'STORY_WRITE', authentication)")
    public ResponseEntity<StoryEstimateResponse> estimate(UUID projectId, UUID storyId) {
        return ResponseEntity.ok(StoryEstimateResponseMapper.toResponse(
                estimateStory.handle(new EstimateStoryQuery(projectId, storyId))));
    }
}
