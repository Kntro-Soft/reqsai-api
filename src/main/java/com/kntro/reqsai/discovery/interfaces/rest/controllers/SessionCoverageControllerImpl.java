package com.kntro.reqsai.discovery.interfaces.rest.controllers;

import com.kntro.reqsai.discovery.application.command.GenerateStoryFromSegmentCommand;
import com.kntro.reqsai.discovery.application.handler.GenerateStoryFromSegmentCommandHandler;
import com.kntro.reqsai.discovery.application.handler.GetSessionCoverageQueryHandler;
import com.kntro.reqsai.discovery.application.query.GetSessionCoverageQuery;
import com.kntro.reqsai.discovery.interfaces.rest.dto.response.SessionCoverageResponse;
import com.kntro.reqsai.discovery.interfaces.rest.dto.response.SuggestionResponse;
import com.kntro.reqsai.discovery.interfaces.rest.mappers.response.SessionCoverageResponseMapper;
import com.kntro.reqsai.discovery.interfaces.rest.mappers.response.SuggestionResponseMapper;
import com.kntro.reqsai.discovery.interfaces.rest.swagger.SessionCoverageController;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Implementation of the {@link SessionCoverageController} API contract. */
@RestController
@RequiredArgsConstructor
public class SessionCoverageControllerImpl implements SessionCoverageController {

    private final GetSessionCoverageQueryHandler getCoverage;
    private final GenerateStoryFromSegmentCommandHandler generateStory;

    @Override
    @PreAuthorize("@authz.projectPermission(#projectId, 'SESSION_READ', authentication)")
    public ResponseEntity<SessionCoverageResponse> get(UUID projectId, UUID sessionId) {
        return ResponseEntity.ok(SessionCoverageResponseMapper
                .toResponse(getCoverage.handle(new GetSessionCoverageQuery(projectId, sessionId))));
    }

    @Override
    @PreAuthorize("@authz.projectPermission(#projectId, 'SESSION_RUN', authentication)")
    public ResponseEntity<List<SuggestionResponse>> generateStory(UUID projectId, UUID sessionId, int sequence) {
        return ResponseEntity
                .ok(generateStory.handle(new GenerateStoryFromSegmentCommand(projectId, sessionId, sequence)).stream()
                        .map(SuggestionResponseMapper::toResponse).toList());
    }
}
