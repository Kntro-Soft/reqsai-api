package com.kntro.reqsai.discovery.interfaces.rest.swagger;

import com.kntro.reqsai.discovery.interfaces.rest.dto.response.SessionCoverageResponse;
import com.kntro.reqsai.discovery.interfaces.rest.dto.response.SuggestionResponse;
import com.kntro.reqsai.shared.infrastructure.configuration.ApiVersioning;
import com.kntro.reqsai.shared.infrastructure.documentation.openapi.OpenApiConfiguration;
import com.kntro.reqsai.shared.infrastructure.documentation.openapi.annotations.ApiResponseNotFound;
import com.kntro.reqsai.shared.infrastructure.documentation.openapi.annotations.ApiStandardErrorResponses;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.List;
import java.util.UUID;

/**
 * API contract for the coverage of a meeting by its stories; implemented by
 * {@code controllers.SessionCoverageControllerImpl}. Tenant-scoped: the schema
 * is resolved from the JWT {@code orgId}.
 */
@RequestMapping(path = ApiVersioning.BASE
        + "/projects/{projectId}/sessions/{sessionId}/coverage", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Session coverage", description = "What of a meeting no story covers")
public interface SessionCoverageController {

    @Operation(summary = "See what of the meeting no story covers", description = """
            Returns the share of the transcript the stories cover and the relevant segments none does, \
            each with its moment in the meeting. A segment counts as covered when the source fragments of \
            the stories overlap at least half of it; greetings and filler are left out. No AI is used. \
            The session must have finished: a session still recording, paused or processing answers \
            422 SESSION_NOT_FINISHED. Requires the SESSION_READ project permission.""")
    @ApiResponse(responseCode = "200", description = "Coverage of the session", content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = SessionCoverageResponse.class)))
    @ApiResponse(responseCode = "422", description = "SESSION_NOT_FINISHED: the session is still being captured or processed")
    @ApiResponseNotFound
    @ApiStandardErrorResponses
    @SecurityRequirement(name = OpenApiConfiguration.BEARER_SCHEME)
    @GetMapping(version = ApiVersioning.V1)
    ResponseEntity<SessionCoverageResponse> get(
            @Parameter(description = "Project the session belongs to", required = true) @PathVariable UUID projectId,
            @Parameter(description = "Session whose coverage to show", required = true) @PathVariable UUID sessionId);

    @Operation(summary = "Generate a story from an uncovered fragment", description = """
            Runs the regular extraction over one segment of the finished session and returns the \
            suggestions raised, in draft, each keeping that fragment as its origin; they are reviewed \
            like any other suggestion of the session. The list is empty when the backlog or a pending \
            suggestion already covers it. Consumes the AI allowance (402 AI_QUOTA_EXCEEDED when spent, \
            checked before the model is called; 422 REQUIREMENT_GENERATION_FAILED when no model is \
            available). Requires the SESSION_RUN project permission.""")
    @ApiResponse(responseCode = "200", description = "Suggestions raised from the segment", content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE))
    @ApiResponseNotFound
    @ApiStandardErrorResponses
    @SecurityRequirement(name = OpenApiConfiguration.BEARER_SCHEME)
    @PostMapping(path = "/segments/{sequence}/story", version = ApiVersioning.V1)
    ResponseEntity<List<SuggestionResponse>> generateStory(
            @Parameter(description = "Project the session belongs to", required = true) @PathVariable UUID projectId,
            @Parameter(description = "Session the segment belongs to", required = true) @PathVariable UUID sessionId,
            @Parameter(description = "Sequence of the transcript segment", required = true) @PathVariable int sequence);
}
