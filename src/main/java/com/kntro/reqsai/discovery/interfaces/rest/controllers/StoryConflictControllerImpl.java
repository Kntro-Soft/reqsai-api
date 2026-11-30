package com.kntro.reqsai.discovery.interfaces.rest.controllers;

import com.kntro.reqsai.discovery.application.handler.DetectStoryConflictsQueryHandler;
import com.kntro.reqsai.discovery.application.query.DetectStoryConflictsQuery;
import com.kntro.reqsai.discovery.interfaces.rest.dto.response.StoryConflictsResponse;
import com.kntro.reqsai.discovery.interfaces.rest.mappers.response.StoryConflictsResponseMapper;
import com.kntro.reqsai.discovery.interfaces.rest.swagger.StoryConflictController;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Implementation of the {@link StoryConflictController} API contract. */
@RestController
@RequiredArgsConstructor
public class StoryConflictControllerImpl implements StoryConflictController {

    private final DetectStoryConflictsQueryHandler detectConflicts;

    @Override
    @PreAuthorize("@authz.projectPermission(#projectId, 'STORY_READ', authentication)")
    public ResponseEntity<StoryConflictsResponse> detect(UUID projectId, UUID storyId) {
        return ResponseEntity.ok(StoryConflictsResponseMapper.toResponse(
                detectConflicts.handle(new DetectStoryConflictsQuery(projectId, storyId))));
    }
}
