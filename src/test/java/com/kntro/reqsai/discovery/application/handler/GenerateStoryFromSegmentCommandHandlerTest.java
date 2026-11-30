package com.kntro.reqsai.discovery.application.handler;

import com.kntro.reqsai.discovery.application.command.GenerateStoryFromSegmentCommand;
import com.kntro.reqsai.discovery.application.port.DiscoverySessionRepository;
import com.kntro.reqsai.discovery.application.port.GenerationContext;
import com.kntro.reqsai.discovery.application.port.GenerationResult;
import com.kntro.reqsai.discovery.application.port.RequirementGenerationPort;
import com.kntro.reqsai.discovery.application.port.TranscriptSegmentRepository;
import com.kntro.reqsai.discovery.application.service.QuoteLocator;
import com.kntro.reqsai.discovery.application.service.RealtimeSuggestionService;
import com.kntro.reqsai.discovery.application.service.SuggestionCreationService;
import com.kntro.reqsai.discovery.domain.exception.DiscoveryError;
import com.kntro.reqsai.discovery.domain.model.DiscoverySession;
import com.kntro.reqsai.discovery.domain.model.TranscriptSegment;
import com.kntro.reqsai.discovery.mothers.DiscoverySessionMother;
import com.kntro.reqsai.shared.application.ai.AiQuotaGuard;
import com.kntro.reqsai.shared.domain.exception.DomainException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@DisplayName("Application: Generate a story from a transcript segment")
@ExtendWith(MockitoExtension.class)
class GenerateStoryFromSegmentCommandHandlerTest {

    @Mock
    private DiscoverySessionRepository sessions;
    @Mock
    private TranscriptSegmentRepository segments;
    @Mock
    private RequirementGenerationPort generation;
    @Mock
    private RealtimeSuggestionService contextService;
    @Mock
    private SuggestionCreationService suggestionCreation;
    @Mock
    private AiQuotaGuard quota;
    @InjectMocks
    private GenerateStoryFromSegmentCommandHandler handler;

    private static DiscoverySession stopped() {
        DiscoverySession session = DiscoverySessionMother.draft().build();
        session.uploadTranscript("texto", 10_000L);
        return session;
    }

    private static TranscriptSegment segment(DiscoverySession session) {
        return new TranscriptSegment(session.getId(), 2, "0", "También queremos avisar al cliente por WhatsApp", 4_000,
                8_000, true);
    }

    @Test
    @DisplayName("Given an uncovered segment, when the analyst generates a story, then the extraction runs over that segment and the suggestions keep it as origin")
    void should_extract_over_the_segment_and_keep_it_as_origin() {
        DiscoverySession session = stopped();
        TranscriptSegment segment = segment(session);
        GenerationContext context = org.mockito.Mockito.mock(GenerationContext.class);
        GenerationResult result = new GenerationResult(List.of());
        when(sessions.findById(session.getId())).thenReturn(Optional.of(session));
        when(segments.findFinalBySessionIdBetween(session.getId(), 2, 2)).thenReturn(List.of(segment));
        when(generation.isAvailable()).thenReturn(true);
        when(contextService.contextFor(eq(session.getProjectId()), eq(segment.getText()), any()))
                .thenReturn(Optional.of(context));
        when(generation.generate(segment.getText(), session.getLanguage().value(), context)).thenReturn(result);
        when(suggestionCreation.createSuggestions(eq(result), eq(session.getId()), eq(session.getProjectId()),
                any(QuoteLocator.class))).thenReturn(List.of());

        List<?> created = handler
                .handle(new GenerateStoryFromSegmentCommand(session.getProjectId(), session.getId(), 2));

        assertThat(created).isEmpty();
        verify(quota).assertAvailable();
        verify(suggestionCreation).createSuggestions(eq(result), eq(session.getId()), eq(session.getProjectId()),
                any(QuoteLocator.class));
    }

    @Test
    @DisplayName("Given the allowance is spent, when the analyst generates a story, then it fails before the model is called")
    void should_check_the_quota_before_calling_the_model() {
        DiscoverySession session = stopped();
        when(sessions.findById(session.getId())).thenReturn(Optional.of(session));
        when(segments.findFinalBySessionIdBetween(session.getId(), 2, 2)).thenReturn(List.of(segment(session)));
        when(generation.isAvailable()).thenReturn(true);
        doThrow(new IllegalStateException("quota")).when(quota).assertAvailable();

        assertThatThrownBy(
                () -> handler.handle(new GenerateStoryFromSegmentCommand(session.getProjectId(), session.getId(), 2)))
                .isInstanceOf(IllegalStateException.class);
        verify(generation, never()).generate(any(), any(), any());
        verifyNoInteractions(suggestionCreation, contextService);
    }

    @Test
    @DisplayName("A session still being captured cannot generate: SESSION_NOT_FINISHED")
    void should_refuse_a_session_that_has_not_finished() {
        DiscoverySession session = DiscoverySessionMother.draft().build();
        when(sessions.findById(session.getId())).thenReturn(Optional.of(session));

        assertThatThrownBy(
                () -> handler.handle(new GenerateStoryFromSegmentCommand(session.getProjectId(), session.getId(), 2)))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.error()).isEqualTo(DiscoveryError.SESSION_NOT_FINISHED));
        verifyNoInteractions(generation, quota);
    }

    @Test
    @DisplayName("An unknown segment is not found and the model is not called")
    void should_not_find_an_unknown_segment() {
        DiscoverySession session = stopped();
        when(sessions.findById(session.getId())).thenReturn(Optional.of(session));
        when(segments.findFinalBySessionIdBetween(session.getId(), 9, 9)).thenReturn(List.of());

        assertThatThrownBy(
                () -> handler.handle(new GenerateStoryFromSegmentCommand(session.getProjectId(), session.getId(), 9)))
                .isInstanceOfSatisfying(com.kntro.reqsai.shared.domain.exception.EntityNotFoundException.class,
                        e -> assertThat(e.error()).isEqualTo(DiscoveryError.TRANSCRIPT_SEGMENT_NOT_FOUND));
        verifyNoInteractions(generation, quota);
    }
}
