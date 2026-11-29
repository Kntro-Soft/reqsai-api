package com.kntro.reqsai.discovery.interfaces.rest.controllers;

import com.kntro.reqsai.discovery.application.handler.GenerateSessionFollowUpQueryHandler;
import com.kntro.reqsai.discovery.application.query.GenerateSessionFollowUpQuery;
import com.kntro.reqsai.discovery.interfaces.rest.dto.response.SessionFollowUpResponse;
import com.kntro.reqsai.discovery.interfaces.rest.mappers.response.SessionFollowUpResponseMapper;
import com.kntro.reqsai.discovery.interfaces.rest.swagger.SessionFollowUpController;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Implementation of the {@link SessionFollowUpController} API contract. */
@RestController
@RequiredArgsConstructor
public class SessionFollowUpControllerImpl implements SessionFollowUpController {

    private final GenerateSessionFollowUpQueryHandler generateFollowUp;

    @Override
    @PreAuthorize("@authz.projectPermission(#projectId, 'SESSION_READ', authentication)")
    public ResponseEntity<SessionFollowUpResponse> generate(UUID projectId, UUID sessionId) {
        return ResponseEntity.ok(SessionFollowUpResponseMapper.toResponse(
                generateFollowUp.handle(new GenerateSessionFollowUpQuery(projectId, sessionId))));
    }
}
