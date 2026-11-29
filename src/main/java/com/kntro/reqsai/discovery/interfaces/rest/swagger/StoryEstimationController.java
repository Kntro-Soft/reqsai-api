package com.kntro.reqsai.discovery.interfaces.rest.swagger;

import com.kntro.reqsai.discovery.interfaces.rest.dto.response.StoryEstimateResponse;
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
 * API contract to estimate a story with AI; implemented by {@code controllers.StoryEstimationControllerImpl}.
 * Tenant-scoped: the schema is resolved from the JWT {@code orgId}.
 */
@RequestMapping(path = ApiVersioning.BASE + "/projects/{projectId}/stories/{storyId}/estimate",
        produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Story estimation", description = "Suggest the story points of a story with its reason and references")
public interface StoryEstimationController {

    @Operation(
            summary = "Suggest the story points of a story",
            description = """
                    Asks the AI for the points of the story, on the team's scale (1, 2, 3, 5, 8, 13, 21), with a \
                    short reason and a confidence. The model is given the story, the project's profile and up to \
                    3 similar stories of the project that already have points, found by meaning, to calibrate \
                    what a point means for this team; they come back in `similarStories`. With none, the \
                    confidence is LOW. From 13 points `splitRecommended` is true. **Nothing is stored**: the \
                    story changes only when the analyst applies the value by editing `storyPoints`. A value \
                    outside the scale, or a reply that is not usable, is asked for once more and then answers \
                    422 REQUIREMENT_GENERATION_FAILED. Needs the monthly AI allowance (402 AI_QUOTA_EXCEEDED, \
                    checked before the model is called) and is metered as `STORY_ESTIMATION`. Requires \
                    STORY_WRITE.""")
    @ApiResponse(
            responseCode = "200",
            description = "The suggestion; the story is unchanged",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = StoryEstimateResponse.class),
                    examples = @ExampleObject(value = """
                            {
                              "storyId": "019756a0-1234-7abc-8def-000000000010",
                              "suggestedPoints": 5,
                              "reason": "Es parecida a «Reservar una mesa» (5), pero suma el pago con tarjeta.",
                              "confidence": "MEDIUM",
                              "similarStories": [
                                {
                                  "id": "019756a0-1234-7abc-8def-000000000011",
                                  "title": "Reservar una mesa en línea",
                                  "points": 5,
                                  "similarity": 0.82
                                }
                              ],
                              "splitRecommended": false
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
    ResponseEntity<StoryEstimateResponse> estimate(
            @Parameter(description = "Project the story belongs to", required = true)
            @PathVariable UUID projectId,
            @Parameter(description = "Story to estimate", required = true)
            @PathVariable UUID storyId);
}
