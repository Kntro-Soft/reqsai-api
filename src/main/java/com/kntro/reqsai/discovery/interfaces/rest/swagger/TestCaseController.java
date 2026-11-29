package com.kntro.reqsai.discovery.interfaces.rest.swagger;

import com.kntro.reqsai.discovery.interfaces.rest.dto.response.StoryTestCasesResponse;
import com.kntro.reqsai.shared.infrastructure.configuration.ApiVersioning;
import com.kntro.reqsai.shared.infrastructure.documentation.openapi.OpenApiConfiguration;
import com.kntro.reqsai.shared.infrastructure.documentation.openapi.annotations.ApiResponseBadRequest;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.UUID;

/**
 * API contract for the test cases derived from acceptance criteria; implemented by
 * {@code controllers.TestCaseControllerImpl}. Tenant-scoped: the schema is resolved from the JWT {@code orgId}.
 */
@RequestMapping(path = ApiVersioning.BASE + "/projects/{projectId}", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Test cases", description = "Test cases derived from the acceptance criteria of the stories")
public interface TestCaseController {

    String CSV = "text/csv";
    String MARKDOWN = "text/markdown";

    @Operation(
            summary = "Get the test cases of a story",
            description = """
                    Derives one test case per acceptance criterion of the story, by rules and without AI: the \
                    scenario is the title, the Given the preconditions, the When the steps and the Then the \
                    expected result. They are a starting point for the team to review. Nothing is stored. A story \
                    without criteria answers 422 STORY_WITHOUT_CRITERIA. Requires the STORY_READ project \
                    permission.""")
    @ApiResponse(responseCode = "200", description = "The test cases of the story",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = StoryTestCasesResponse.class)))
    @ApiResponse(responseCode = "422", description = "STORY_WITHOUT_CRITERIA: the story has no acceptance criteria")
    @ApiResponseNotFound
    @ApiStandardErrorResponses
    @SecurityRequirement(name = OpenApiConfiguration.BEARER_SCHEME)
    @GetMapping(path = "/stories/{storyId}/test-cases", version = ApiVersioning.V1)
    ResponseEntity<StoryTestCasesResponse> getForStory(
            @Parameter(description = "Project the story belongs to", required = true) @PathVariable UUID projectId,
            @Parameter(description = "Story whose test cases to derive", required = true) @PathVariable UUID storyId);

    @Operation(
            summary = "Export the test cases of the project",
            description = """
                    Downloads, as CSV (`csv`) or Markdown (`md`), the test cases of every story of the project that \
                    has acceptance criteria, or only those in the given `status` (for example APPROVED). The CSV \
                    has one row per test case with the story it comes from (`story_id`, `story_title`, \
                    `story_status`, `test_case`, `title`, `preconditions`, `steps`, `expected_result`); cells that \
                    could run as a formula are neutralized. `language` (`es` by default, or `en`) sets the \
                    language of the Markdown. At most 1000 stories are read. No AI. When no story has criteria it \
                    answers 422 STORY_WITHOUT_CRITERIA and no file is made; an unsupported format or status, 400. \
                    Requires the STORY_READ project permission.""")
    @ApiResponse(responseCode = "200", description = "The test cases, as an attachment",
            content = {
                    @Content(mediaType = CSV, schema = @Schema(type = "string")),
                    @Content(mediaType = MARKDOWN, schema = @Schema(type = "string"))})
    @ApiResponse(responseCode = "422", description = "STORY_WITHOUT_CRITERIA: no story has acceptance criteria")
    @ApiResponseBadRequest
    @ApiStandardErrorResponses
    @SecurityRequirement(name = OpenApiConfiguration.BEARER_SCHEME)
    @GetMapping(path = "/test-cases", version = ApiVersioning.V1,
            produces = {CSV, MARKDOWN, MediaType.APPLICATION_JSON_VALUE, MediaType.APPLICATION_PROBLEM_JSON_VALUE})
    ResponseEntity<byte[]> export(
            @Parameter(description = "Project whose test cases to export", required = true)
            @PathVariable UUID projectId,
            @Parameter(description = "File format: csv or md", example = "csv")
            @RequestParam(defaultValue = "csv") String format,
            @Parameter(description = "Only the stories in this status (DRAFT, APPROVED, REJECTED, MERGED or "
                    + "EXPORTED); all of them when omitted", example = "APPROVED")
            @RequestParam(required = false) String status,
            @Parameter(description = "Language of the Markdown: es or en", example = "es")
            @RequestParam(defaultValue = "es") String language);
}
