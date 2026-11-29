package com.kntro.reqsai.discovery.interfaces.rest.swagger;

import com.kntro.reqsai.discovery.interfaces.rest.dto.response.StoryConflictsResponse;
import com.kntro.reqsai.shared.infrastructure.configuration.ApiVersioning;
import com.kntro.reqsai.shared.infrastructure.documentation.openapi.OpenApiConfiguration;
import com.kntro.reqsai.shared.infrastructure.documentation.openapi.annotations.ApiResponseNotFound;
import com.kntro.reqsai.shared.infrastructure.documentation.openapi.annotations.ApiStandardErrorResponses;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.UUID;

/**
 * API contract to review a story for conflicts with the backlog; implemented by
 * {@code controllers.StoryConflictControllerImpl}. Tenant-scoped: the schema is resolved from the JWT {@code orgId}.
 */
@RequestMapping(path = ApiVersioning.BASE + "/projects/{projectId}/stories/{storyId}/conflicts",
        produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Story conflicts", description = "Find the stories of the backlog that duplicate or contradict a story")
public interface StoryConflictController {

    @Operation(
            summary = "Review a story for duplicates and contradictions",
            description = """
                    Finds, by meaning, the up to 5 stories of the project most like this one and asks the AI to \
                    classify each as DUPLICADA, CONTRADICTORIA, COMPLEMENTARIA or SIN_RELACION, with a sentence \
                    that says what is duplicated or which rule clashes with which. However large the backlog is, \
                    only those 5 are compared. When no story is like this one (or the story is not indexed) \
                    `compared` is 0, `items` is empty and the model is not called nor the AI allowance spent. \
                    **Nothing is stored and nothing is blocked**: the analyst decides. Needs the monthly AI \
                    allowance (402 AI_QUOTA_EXCEEDED, checked before the model is called) and is metered as \
                    `STORY_CONFLICTS`; an unusable reply is asked for once more and then answers 422 \
                    REQUIREMENT_GENERATION_FAILED. Requires STORY_READ.""")
    @ApiResponse(
            responseCode = "200",
            description = "The comparison; the story and the backlog are unchanged",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = StoryConflictsResponse.class),
                    examples = @ExampleObject(value = """
                            {
                              "storyId": "019756a0-1234-7abc-8def-000000000010",
                              "compared": 1,
                              "items": [
                                {
                                  "storyId": "019756a0-1234-7abc-8def-000000000011",
                                  "title": "Cancelar una reserva hasta 24 horas antes",
                                  "relation": "CONTRADICTORIA",
                                  "explanation": "Esta permite cancelar hasta 24 horas antes y la otra hasta 2 horas antes.",
                                  "similarity": 0.88
                                }
                              ]
                            }""")))
    @ApiResponse(responseCode = "402",
            description = "The organization's monthly AI allowance is spent (AI_QUOTA_EXCEEDED)",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "422",
            description = "The AI is not available, or its reply could not be used (REQUIREMENT_GENERATION_FAILED)",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponseNotFound
    @ApiStandardErrorResponses
    @SecurityRequirement(name = OpenApiConfiguration.BEARER_SCHEME)
    @PostMapping(version = ApiVersioning.V1)
    ResponseEntity<StoryConflictsResponse> detect(
            @Parameter(description = "Project the story belongs to", required = true)
            @PathVariable UUID projectId,
            @Parameter(description = "Story to review", required = true)
            @PathVariable UUID storyId);
}
