package com.kntro.reqsai.discovery.application.handler;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.kntro.reqsai.billing.domain.exception.BillingError;
import com.kntro.reqsai.billing.domain.exception.BillingExceptions;
import com.kntro.reqsai.discovery.application.port.DiscoverySessionRepository;
import com.kntro.reqsai.discovery.application.port.SessionFollowUpPort;
import com.kntro.reqsai.discovery.application.port.SessionFollowUpRequest;
import com.kntro.reqsai.discovery.application.port.SessionFollowUpResult;
import com.kntro.reqsai.discovery.application.port.SuggestionRepository;
import com.kntro.reqsai.discovery.application.port.TranscriptSegmentRepository;
import com.kntro.reqsai.discovery.application.port.UnparseableGenerationException;
import com.kntro.reqsai.discovery.application.port.UserStoryRepository;
import com.kntro.reqsai.discovery.application.query.GenerateSessionFollowUpQuery;
import com.kntro.reqsai.discovery.application.service.SessionSpeakerService;
import com.kntro.reqsai.discovery.domain.exception.DiscoveryError;
import com.kntro.reqsai.discovery.domain.model.DiscoverySession;
import com.kntro.reqsai.discovery.domain.model.Priority;
import com.kntro.reqsai.discovery.domain.model.SpeakerRoster;
import com.kntro.reqsai.discovery.domain.model.Suggestion;
import com.kntro.reqsai.discovery.domain.model.StoryStatus;
import com.kntro.reqsai.discovery.domain.model.SuggestionStatus;
import com.kntro.reqsai.discovery.domain.model.TranscriptSegment;
import com.kntro.reqsai.discovery.domain.model.UserStory;
import com.kntro.reqsai.discovery.mothers.DiscoverySessionMother;
import com.kntro.reqsai.shared.application.ai.AiQuotaGuard;
import com.kntro.reqsai.shared.domain.exception.DomainException;
import com.kntro.reqsai.shared.domain.exception.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@DisplayName("Application: Write the follow-up of a meeting")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class GenerateSessionFollowUpQueryHandlerTest {

    @Mock
    private DiscoverySessionRepository sessions;
    @Mock
    private TranscriptSegmentRepository segments;
    @Mock
    private SessionSpeakerService speakers;
    @Mock
    private UserStoryRepository stories;
    @Mock
    private SuggestionRepository suggestions;
    @Mock
    private SessionFollowUpPort followUp;
    @Mock
    private AiQuotaGuard quota;

    private GenerateSessionFollowUpQueryHandler handler;

    @BeforeEach
    void setUp() {
        handler = new GenerateSessionFollowUpQueryHandler(sessions, segments, speakers, stories, suggestions,
                followUp, quota);
        when(followUp.isAvailable()).thenReturn(true);
        when(speakers.rosterOf(any())).thenReturn(SpeakerRoster.empty());
        when(stories.findAllBySessionId(any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));
        when(suggestions.findAllBySessionIdAndStatus(any(), any())).thenReturn(List.of());
    }

    private DiscoverySession session(String language) {
        DiscoverySession session = DiscoverySessionMother.draft().withLanguage(language).build();
        when(sessions.findById(session.getId())).thenReturn(Optional.of(session));
        return session;
    }

    private static TranscriptSegment segment(DiscoverySession session, int sequence, String text) {
        return new TranscriptSegment(session.getId(), sequence, null, text, sequence * 1000L, sequence * 1000L + 900, true);
    }

    private static GenerateSessionFollowUpQuery query(DiscoverySession session) {
        return new GenerateSessionFollowUpQuery(session.getProjectId(), session.getId());
    }

    private DiscoverySession sessionWithTranscript() {
        DiscoverySession session = session("es-PE");
        when(segments.findAllBySessionId(session.getId())).thenReturn(List.of(
                segment(session, 1, "Necesito que el comensal reserve una mesa en línea."),
                segment(session, 2, "¿Se puede cancelar hasta el mismo día? No lo sé todavía.")));
        return session;
    }

    @Test
    @DisplayName("Given a session with a transcript, stories and an open question, when the analyst asks for the follow-up, then the model gets all three in the session's language and the summary comes back")
    void should_write_the_follow_up() {
        DiscoverySession session = sessionWithTranscript();
        UserStory story = new UserStory(session.getId(), session.getProjectId(), "Reservar una mesa", "comensal",
                "reservar", "comer", Priority.HIGH, 3);
        when(stories.findAllBySessionId(any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(story)));
        when(suggestions.findAllBySessionIdAndStatus(session.getId(), SuggestionStatus.PENDING)).thenReturn(List.of(
                Suggestion.clarifyingQuestion(session.getId(), session.getProjectId(), "¿Cuántos comensales por mesa?"),
                Suggestion.newStory(session.getId(), session.getProjectId(), "Otra", "r", "a", "b", Priority.LOW, 1)));
        when(followUp.write(any())).thenReturn(new SessionFollowUpResult("Hablamos de reservas.",
                List.of(new SessionFollowUpResult.Point("Reservar en línea.", "reserve una mesa en línea")),
                List.of(new SessionFollowUpResult.Point("¿Cancelan el mismo día?", null))));

        SessionFollowUp result = handler.handle(query(session));

        assertThat(result.summary()).isEqualTo("Hablamos de reservas.");
        assertThat(result.language()).isEqualTo("es-PE");
        assertThat(result.decisions()).singleElement().satisfies(p -> assertThat(p.evidence()).isEqualTo("reserve una mesa en línea"));
        assertThat(result.openQuestions()).singleElement().satisfies(p -> assertThat(p.evidence()).isNull());
        ArgumentCaptor<SessionFollowUpRequest> request = ArgumentCaptor.forClass(SessionFollowUpRequest.class);
        verify(followUp).write(request.capture());
        assertThat(request.getValue().language()).isEqualTo("es-PE");
        assertThat(request.getValue().transcript()).contains("Necesito que el comensal reserve una mesa en línea.")
                .contains("¿Se puede cancelar hasta el mismo día?");
        assertThat(request.getValue().stories()).extracting(SessionFollowUpRequest.StoryLine::title)
                .containsExactly("Reservar una mesa");
        assertThat(request.getValue().pendingQuestions()).containsExactly("¿Cuántos comensales por mesa?");
        verify(quota).assertAvailable();
    }

    @Test
    @DisplayName("Given a rejected story, when the follow-up is asked, then the model is not given it: the client never agreed to it")
    void should_not_give_rejected_stories_to_the_model() {
        DiscoverySession session = sessionWithTranscript();
        UserStory kept = new UserStory(session.getId(), session.getProjectId(), "Reservar una mesa", "comensal",
                "reservar", "comer", Priority.HIGH, 3);
        UserStory declined = new UserStory(session.getId(), session.getProjectId(), "Registrar un no-show",
                "administrador", "marcar no-show", "llevar la cuenta", Priority.LOW, 2);
        declined.changeReviewStatus(StoryStatus.REJECTED);
        when(stories.findAllBySessionId(any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(kept, declined)));
        when(followUp.write(any())).thenReturn(new SessionFollowUpResult("Hablamos de reservas.", List.of(), List.of()));

        handler.handle(query(session));

        ArgumentCaptor<SessionFollowUpRequest> request = ArgumentCaptor.forClass(SessionFollowUpRequest.class);
        verify(followUp).write(request.capture());
        assertThat(request.getValue().stories()).extracting(SessionFollowUpRequest.StoryLine::title)
                .containsExactly("Reservar una mesa");
    }

    @Test
    @DisplayName("A session without segments uses its stored transcript")
    void should_fall_back_to_the_stored_transcript() {
        DiscoverySession session = session("en-US");
        session.uploadTranscript("Client: I need online booking.", 5_000L);
        when(segments.findAllBySessionId(session.getId())).thenReturn(List.of());
        when(followUp.write(any())).thenReturn(new SessionFollowUpResult("Summary.", List.of(), List.of()));

        handler.handle(query(session));

        ArgumentCaptor<SessionFollowUpRequest> request = ArgumentCaptor.forClass(SessionFollowUpRequest.class);
        verify(followUp).write(request.capture());
        assertThat(request.getValue().transcript()).isEqualTo("Client: I need online booking.");
        assertThat(request.getValue().language()).isEqualTo("en-US");
    }

    @Test
    @DisplayName("Given a session without a transcript, when the analyst asks, then it answers SESSION_WITHOUT_CONTENT before any quota check or model call")
    void should_refuse_a_session_without_content() {
        DiscoverySession session = session("es-PE");
        when(segments.findAllBySessionId(session.getId())).thenReturn(List.of());

        assertThatThrownBy(() -> handler.handle(query(session)))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.error()).isEqualTo(DiscoveryError.SESSION_WITHOUT_CONTENT));
        verifyNoInteractions(quota);
        verify(followUp, never()).write(any());
    }

    @Test
    @DisplayName("Partial (non final) segments do not count as content")
    void should_ignore_partial_segments() {
        DiscoverySession session = session("es-PE");
        when(segments.findAllBySessionId(session.getId())).thenReturn(List.of(
                new TranscriptSegment(session.getId(), 0, null, "hipótesis parcial", 0, 500, false)));

        assertThatThrownBy(() -> handler.handle(query(session))).isInstanceOf(DomainException.class);
    }

    @Test
    @DisplayName("Evidence that is not really in the transcript is dropped, the point is kept; accents and case do not matter")
    void should_drop_invented_evidence() {
        DiscoverySession session = sessionWithTranscript();
        when(followUp.write(any())).thenReturn(new SessionFollowUpResult("Resumen.",
                List.of(new SessionFollowUpResult.Point("Reservar.", "NECESITO que el COMENSAL reserve una mesa"),
                        new SessionFollowUpResult.Point("Inventada.", "se pagará por adelantado con tarjeta"),
                        new SessionFollowUpResult.Point("Corta.", "mesa")),
                List.of(new SessionFollowUpResult.Point("¿Cancelan?", "hasta el mismo dia... no lo se todavia"))));

        SessionFollowUp result = handler.handle(query(session));

        assertThat(result.decisions()).extracting(SessionFollowUp.Point::evidence)
                .containsExactly("NECESITO que el COMENSAL reserve una mesa", null, null);
        assertThat(result.decisions()).extracting(SessionFollowUp.Point::text)
                .containsExactly("Reservar.", "Inventada.", "Corta.");
        assertThat(result.openQuestions().getFirst().evidence()).isNotNull();
    }

    @Test
    @DisplayName("A very long conversation keeps its last part, from the start of a line")
    void should_keep_the_last_part_of_a_long_conversation() {
        String line = "x".repeat(99) + "\n";
        String transcript = line.repeat(1_000);

        String kept = GenerateSessionFollowUpQueryHandler.lastPart(transcript);

        assertThat(kept.length()).isLessThanOrEqualTo(GenerateSessionFollowUpQueryHandler.MAX_TRANSCRIPT_CHARS);
        assertThat(kept).startsWith("xxxx").endsWith("x\n");
        assertThat(GenerateSessionFollowUpQueryHandler.lastPart("corta")).isEqualTo("corta");
    }

    @Test
    @DisplayName("An unusable reply is asked for once more and then answers REQUIREMENT_GENERATION_FAILED")
    void should_ask_again_and_then_fail() {
        DiscoverySession session = sessionWithTranscript();
        when(followUp.write(any()))
                .thenThrow(new UnparseableGenerationException("no JSON", null))
                .thenReturn(new SessionFollowUpResult("Resumen.", List.of(), List.of()));

        assertThat(handler.handle(query(session)).summary()).isEqualTo("Resumen.");
        verify(followUp, times(2)).write(any());

        when(followUp.write(any())).thenThrow(new UnparseableGenerationException("no JSON", null));
        assertThatThrownBy(() -> handler.handle(query(session)))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.error()).isEqualTo(DiscoveryError.REQUIREMENT_GENERATION_FAILED));
    }

    @Test
    @DisplayName("With the monthly allowance spent it fails with the guard's own error before calling the model")
    void should_check_the_quota_before_calling_the_model() {
        DiscoverySession session = sessionWithTranscript();
        DomainException exceeded = BillingExceptions.aiQuotaExceeded("FREE", 100_000, 100_000, Instant.now());
        doThrow(exceeded).when(quota).assertAvailable();

        assertThatThrownBy(() -> handler.handle(query(session)))
                .isSameAs(exceeded)
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.error()).isEqualTo(BillingError.AI_QUOTA_EXCEEDED));
        verify(followUp, never()).write(any());
    }

    @Test
    @DisplayName("With no AI available it answers REQUIREMENT_GENERATION_FAILED without checking the quota")
    void should_fail_when_the_ai_is_not_available() {
        DiscoverySession session = sessionWithTranscript();
        when(followUp.isAvailable()).thenReturn(false);

        assertThatThrownBy(() -> handler.handle(query(session)))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.error()).isEqualTo(DiscoveryError.REQUIREMENT_GENERATION_FAILED));
        verifyNoInteractions(quota);
    }

    @Test
    @DisplayName("A session of another project, or an unknown one, is not found")
    void should_not_find_a_session_of_another_project() {
        DiscoverySession session = sessionWithTranscript();

        assertThatThrownBy(() -> handler.handle(new GenerateSessionFollowUpQuery(UUID.randomUUID(), session.getId())))
                .isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> handler.handle(new GenerateSessionFollowUpQuery(session.getProjectId(), UUID.randomUUID())))
                .isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    @DisplayName("The text of the meeting never reaches a log: only counts are written")
    void should_log_only_counts() {
        Logger logger = (Logger) LoggerFactory.getLogger(GenerateSessionFollowUpQueryHandler.class);
        Level previous = logger.getLevel();
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        logger.setLevel(Level.TRACE);
        try {
            DiscoverySession session = sessionWithTranscript();
            when(followUp.write(any()))
                    .thenThrow(new UnparseableGenerationException("SECRETO en el mensaje", null))
                    .thenReturn(new SessionFollowUpResult("RESUMEN CONFIDENCIAL",
                            List.of(new SessionFollowUpResult.Point("DECISION CONFIDENCIAL", "reserve una mesa")), List.of()));

            handler.handle(query(session));
        } finally {
            logger.detachAppender(appender);
            logger.setLevel(previous);
        }

        assertThat(appender.list).isNotEmpty();
        assertThat(appender.list).allSatisfy(event -> assertThat(event.getFormattedMessage())
                .doesNotContain("comensal").doesNotContain("CONFIDENCIAL").doesNotContain("SECRETO")
                .doesNotContain("reserve una mesa"));
    }
}
