package com.kntro.reqsai.discovery.application.handler;

import com.kntro.reqsai.discovery.application.command.GenerateStoryFromSegmentCommand;
import com.kntro.reqsai.discovery.application.port.DiscoverySessionRepository;
import com.kntro.reqsai.discovery.application.port.GenerationContext;
import com.kntro.reqsai.discovery.application.port.GenerationResult;
import com.kntro.reqsai.discovery.application.port.RequirementGenerationPort;
import com.kntro.reqsai.discovery.application.port.TranscriptSegmentRepository;
import com.kntro.reqsai.discovery.application.port.UnparseableGenerationException;
import com.kntro.reqsai.discovery.application.service.QuoteLocator;
import com.kntro.reqsai.discovery.application.service.RealtimeSuggestionService;
import com.kntro.reqsai.discovery.application.service.SuggestionCreationService;
import com.kntro.reqsai.discovery.domain.exception.DiscoveryExceptions;
import com.kntro.reqsai.discovery.domain.model.DiscoverySession;
import com.kntro.reqsai.discovery.domain.model.Suggestion;
import com.kntro.reqsai.discovery.domain.model.TranscriptSegment;
import com.kntro.reqsai.shared.application.ai.AiFeature;
import com.kntro.reqsai.shared.application.ai.AiQuotaGuard;
import com.kntro.reqsai.shared.application.ai.AiUsageScope;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * "Generar historia" on an uncovered fragment (F4): runs the regular extraction
 * over that one segment of a finished session and leaves the result as pending
 * suggestions of the session, each keeping the fragment as its origin, to
 * review like any other. The segment text is untrusted data for the model.
 * Checks the AI allowance before the model is called. An empty list means the
 * backlog or a pending suggestion already covers it.
 */
@Component
@RequiredArgsConstructor
public class GenerateStoryFromSegmentCommandHandler {

    private final DiscoverySessionRepository sessions;
    private final TranscriptSegmentRepository segments;
    private final RequirementGenerationPort generation;
    private final RealtimeSuggestionService contextService;
    private final SuggestionCreationService suggestionCreation;
    private final AiQuotaGuard quota;

    @Transactional
    public List<Suggestion> handle(GenerateStoryFromSegmentCommand cmd) {
        DiscoverySession session = sessions.findById(cmd.sessionId())
                .filter(s -> s.getProjectId().equals(cmd.projectId()))
                .orElseThrow(() -> DiscoveryExceptions.sessionNotFound(cmd.sessionId()));
        if (!session.getStatus().isFinished()) {
            throw DiscoveryExceptions.sessionNotFinished(session.getId(), session.getStatus());
        }
        TranscriptSegment segment = segments
                .findFinalBySessionIdBetween(session.getId(), cmd.sequence(), cmd.sequence()).stream().findFirst()
                .orElseThrow(() -> DiscoveryExceptions.transcriptSegmentNotFound(session.getId(), cmd.sequence()));
        if (!generation.isAvailable()) {
            throw DiscoveryExceptions.requirementGenerationFailed("The AI assistant is not available");
        }
        quota.assertAvailable();
        return AiUsageScope.call(AiFeature.FINAL_STORIES, cmd.projectId(), () -> generate(session, segment));
    }

    private List<Suggestion> generate(DiscoverySession session, TranscriptSegment segment) {
        GenerationContext context = contextService.contextFor(session.getProjectId(), segment.getText(), List.of())
                .orElseThrow(() -> DiscoveryExceptions.requirementGenerationFailed(
                        "Project " + session.getProjectId() + " has no context to generate from"));
        GenerationResult result;
        try {
            result = generation.generate(segment.getText(), session.getLanguage().value(), context);
        } catch (UnparseableGenerationException e) {
            throw DiscoveryExceptions.requirementGenerationFailed("The model reply could not be read");
        }
        return suggestionCreation.createSuggestions(result, session.getId(), session.getProjectId(),
                QuoteLocator.of(List.of(segment)));
    }
}
