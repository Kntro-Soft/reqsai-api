package com.kntro.reqsai.discovery.interfaces.rest.swagger;

import com.kntro.reqsai.discovery.interfaces.rest.dto.response.SessionFollowUpResponse;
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
 * API contract for the follow-up of a meeting; implemented by {@code controllers.SessionFollowUpControllerImpl}.
 * Tenant-scoped: the schema is resolved from the JWT {@code orgId}.
 */
@RequestMapping(path = ApiVersioning.BASE + "/projects/{projectId}/sessions/{sessionId}/follow-up",
        produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Session follow-up", description = "A summary of the meeting with its decisions and open questions")
public interface SessionFollowUpController {

    @Operation(
            summary = "Write the follow-up of a meeting",
            description = """
                    Asks the AI for a follow-up of the meeting to confirm what was agreed with the client: a \
                    short summary, the decisions and the questions still open, written in the language of the \
                    session. It rests only on what the transcript says; each decision and question carries the \
                    fragment of the conversation it relies on (`evidence`), and a fragment that is not really in \
                    the transcript is dropped. The model also gets the titles of the stories the meeting produced \
                    and the clarifying questions nobody answered. **Nothing is stored and nothing is sent**: the \
                    analyst reviews, edits and sends it by hand. The text of the meeting is never written to a \
                    log, only counts. A session without a transcript answers 422 SESSION_WITHOUT_CONTENT before \
                    anything else. Needs the monthly AI allowance (402 AI_QUOTA_EXCEEDED, checked before the \
                    model is called) and is metered as `SESSION_FOLLOW_UP`; an unusable reply is asked for once \
                    more and then answers 422 REQUIREMENT_GENERATION_FAILED. Requires SESSION_READ.""")
    @ApiResponse(
            responseCode = "200",
            description = "The follow-up; nothing is stored or sent",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = SessionFollowUpResponse.class),
                    examples = @ExampleObject(value = """
                            {
                              "summary": "Hablamos de cómo el comensal reserva una mesa en línea y de cómo se avisa al restaurante.",
                              "decisions": [
                                {"text": "El comensal podrá reservar una mesa desde la web.",
                                 "evidence": "necesito que el comensal pueda reservar una mesa en línea"}
                              ],
                              "openQuestions": [
                                {"text": "¿Con cuántas horas de anticipación se puede cancelar una reserva?",
                                 "evidence": null}
                              ],
                              "language": "es-PE"
                            }""")))
    @ApiResponse(responseCode = "402",
            description = "The organization's monthly AI allowance is spent (AI_QUOTA_EXCEEDED)",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "422",
            description = "The session has no transcript (SESSION_WITHOUT_CONTENT), or the AI is not available or "
                    + "its reply could not be used (REQUIREMENT_GENERATION_FAILED)",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponseNotFound
    @ApiStandardErrorResponses
    @SecurityRequirement(name = OpenApiConfiguration.BEARER_SCHEME)
    @PostMapping(version = ApiVersioning.V1)
    ResponseEntity<SessionFollowUpResponse> generate(
            @Parameter(description = "Project the session belongs to", required = true) @PathVariable UUID projectId,
            @Parameter(description = "Session to write the follow-up of", required = true) @PathVariable UUID sessionId);
}
