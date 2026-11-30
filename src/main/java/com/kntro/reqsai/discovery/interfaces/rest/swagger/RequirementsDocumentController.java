package com.kntro.reqsai.discovery.interfaces.rest.swagger;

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
 * API contract for the requirements document of a project; implemented by
 * {@code controllers.RequirementsDocumentControllerImpl}. Tenant-scoped: the schema is resolved from the JWT
 * {@code orgId}.
 */
@RequestMapping(path = ApiVersioning.BASE + "/projects/{projectId}/requirements-document")
@Tag(name = "Requirements document", description = "The approved stories of a project as a Word or PDF document")
public interface RequirementsDocumentController {

    String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    String PDF = "application/pdf";

    @Operation(
            summary = "Export the requirements document",
            description = """
                    Downloads the approved stories of the project as a requirements document, in Word (`docx`) \
                    or PDF (`pdf`). It has a cover (project, version, date), a contents list, the project's \
                    constraints and glossary when it has them, and the stories grouped by priority, most urgent \
                    first, each with its role, action, benefit, acceptance criteria and quality score. With \
                    `includeSources=true` each story also carries the quotes of the meetings it comes from. \
                    `language` (`es` by default, or `en`) sets the language of the fixed texts. `template` \
                    (`standard` by default, or `iso29148`) chooses the layout: with `iso29148` the same data goes \
                    in the numbered sections of ISO/IEC/IEEE 29148 (introduction, overall description, specific \
                    requirements, verification and traceability). At most 1000 \
                    stories are included. No AI is used. A project without approved stories answers \
                    422 NO_APPROVED_STORIES and no file is made; an unknown project, 404; an unsupported \
                    format, 400. Requires the STORY_READ project permission.""")
    @ApiResponse(responseCode = "200", description = "The document, as an attachment",
            content = {
                    @Content(mediaType = DOCX, schema = @Schema(type = "string", format = "binary")),
                    @Content(mediaType = PDF, schema = @Schema(type = "string", format = "binary"))})
    @ApiResponse(responseCode = "422", description = "NO_APPROVED_STORIES: the project has no approved stories")
    @ApiResponseBadRequest
    @ApiResponseNotFound
    @ApiStandardErrorResponses
    @SecurityRequirement(name = OpenApiConfiguration.BEARER_SCHEME)
    @GetMapping(version = ApiVersioning.V1,
            produces = {DOCX, PDF, MediaType.APPLICATION_JSON_VALUE, MediaType.APPLICATION_PROBLEM_JSON_VALUE})
    ResponseEntity<byte[]> export(
            @Parameter(description = "Project whose approved stories to export", required = true)
            @PathVariable UUID projectId,
            @Parameter(description = "File format: docx or pdf", example = "docx")
            @RequestParam(defaultValue = "docx") String format,
            @Parameter(description = "Whether each story carries the quotes of the meetings it comes from")
            @RequestParam(defaultValue = "false") boolean includeSources,
            @Parameter(description = "Language of the fixed texts of the document: es or en", example = "es")
            @RequestParam(defaultValue = "es") String language,
            @Parameter(description = "Layout of the document: standard or iso29148", example = "standard")
            @RequestParam(defaultValue = "standard") String template);
}
