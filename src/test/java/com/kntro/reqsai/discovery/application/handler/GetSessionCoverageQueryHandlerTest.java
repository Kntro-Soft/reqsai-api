package com.kntro.reqsai.discovery.application.handler;

import com.kntro.reqsai.discovery.application.port.DiscoverySessionRepository;
import com.kntro.reqsai.discovery.application.port.TranscriptSegmentRepository;
import com.kntro.reqsai.discovery.application.port.UserStoryRepository;
import com.kntro.reqsai.discovery.application.query.GetSessionCoverageQuery;
import com.kntro.reqsai.discovery.application.service.SessionSpeakerService;
import com.kntro.reqsai.discovery.domain.exception.DiscoveryError;
import com.kntro.reqsai.discovery.domain.model.DiscoverySession;
import com.kntro.reqsai.discovery.domain.model.Priority;
import com.kntro.reqsai.discovery.domain.model.SpeakerRoster;
import com.kntro.reqsai.discovery.domain.model.StorySourceFragment;
import com.kntro.reqsai.discovery.domain.model.TranscriptSegment;
import com.kntro.reqsai.discovery.domain.model.UserStory;
import com.kntro.reqsai.discovery.mothers.DiscoverySessionMother;
import com.kntro.reqsai.shared.domain.exception.DomainException;
import com.kntro.reqsai.shared.domain.exception.EntityNotFoundException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@DisplayName("Application: Get Session Coverage")
@ExtendWith(MockitoExtension.class)
class GetSessionCoverageQueryHandlerTest {

    @Mock
    private DiscoverySessionRepository sessions;
    @Mock
    private TranscriptSegmentRepository segments;
    @Mock
    private UserStoryRepository stories;
    @Mock
    private SessionSpeakerService speakers;
    @InjectMocks
    private GetSessionCoverageQueryHandler handler;

    private static DiscoverySession stopped() {
        DiscoverySession session = DiscoverySessionMother.draft().build();
        session.uploadTranscript("texto", 10_000L);
        return session;
    }

    private static TranscriptSegment segment(DiscoverySession session, int sequence, String text, long from, long to) {
        return new TranscriptSegment(session.getId(), sequence, "0", text, from, to, true);
    }

    private static StorySourceFragment fragmentAt(DiscoverySession session, int sequence, String quote) {
        UserStory story = new UserStory(session.getId(), session.getProjectId(), "Reservar mesa", "comensal",
                "reservar una mesa", "no llamar", Priority.HIGH, 3);
        story.recordOrigin(session.getId(), sequence, quote, null);
        return story.getSourceFragments().getFirst();
    }

    @Test
    @DisplayName("Given a finished session whose story quotes a segment, when asked for the coverage, then that segment is covered and the rest is listed")
    void should_report_covered_and_uncovered_segments() {
        DiscoverySession session = stopped();
        when(sessions.findById(session.getId())).thenReturn(Optional.of(session));
        when(segments.findAllBySessionId(session.getId()))
                .thenReturn(List.of(segment(session, 1, "Necesito que el comensal reserve una mesa en línea", 0, 4_000),
                        segment(session, 2, "La reserva se paga por adelantado con tarjeta", 4_000, 8_000)));
        when(stories.findSourceFragmentsBySessionId(session.getId()))
                .thenReturn(List.of(fragmentAt(session, 1, "que el comensal reserve una mesa en línea")));
        when(speakers.rosterOf(session.getId())).thenReturn(SpeakerRoster.empty());

        SessionCoverage result = handler.handle(new GetSessionCoverageQuery(session.getProjectId(), session.getId()));

        assertThat(result.coverage().coveragePercent()).isEqualTo(50);
        assertThat(result.coverage().coveredSegments()).isEqualTo(1);
        assertThat(result.coverage().uncovered()).extracting(TranscriptSegment::getSequence).containsExactly(2);
    }

    @Test
    @DisplayName("A quote that runs across two segments covers both")
    void should_cover_every_segment_a_quote_runs_across() {
        DiscoverySession session = stopped();
        when(sessions.findById(session.getId())).thenReturn(Optional.of(session));
        when(segments.findAllBySessionId(session.getId()))
                .thenReturn(List.of(segment(session, 1, "Necesitamos que el comensal pueda reservar", 0, 4_000),
                        segment(session, 2, "una mesa en línea desde su teléfono", 4_000, 8_000),
                        segment(session, 3, "El gerente quiere ver el reporte de ventas", 8_000, 12_000)));
        when(stories.findSourceFragmentsBySessionId(session.getId()))
                .thenReturn(List.of(fragmentAt(session, 1, "el comensal pueda reservar una mesa en línea")));
        when(speakers.rosterOf(session.getId())).thenReturn(SpeakerRoster.empty());

        SessionCoverage result = handler.handle(new GetSessionCoverageQuery(session.getProjectId(), session.getId()));

        assertThat(result.coverage().coveredSegments()).isEqualTo(2);
        assertThat(result.coverage().uncovered()).extracting(TranscriptSegment::getSequence).containsExactly(3);
    }

    @Test
    @DisplayName("Given a session with no stories, when asked for the coverage, then it is 0 % with every relevant segment uncovered")
    void should_report_zero_percent_without_stories() {
        DiscoverySession session = stopped();
        when(sessions.findById(session.getId())).thenReturn(Optional.of(session));
        when(segments.findAllBySessionId(session.getId())).thenReturn(
                List.of(segment(session, 1, "Necesito que el comensal reserve una mesa en línea", 0, 4_000)));
        when(stories.findSourceFragmentsBySessionId(session.getId())).thenReturn(List.of());
        when(speakers.rosterOf(session.getId())).thenReturn(SpeakerRoster.empty());

        SessionCoverage result = handler.handle(new GetSessionCoverageQuery(session.getProjectId(), session.getId()));

        assertThat(result.coverage().coveragePercent()).isZero();
        assertThat(result.coverage().uncovered()).hasSize(1);
    }

    @Test
    @DisplayName("Given a session still in draft or recording, when asked for the coverage, then it answers SESSION_NOT_FINISHED and reads nothing else")
    void should_refuse_a_session_that_has_not_finished() {
        DiscoverySession session = DiscoverySessionMother.draft().build();
        lenient().when(sessions.findById(session.getId())).thenReturn(Optional.of(session));

        assertThatThrownBy(() -> handler.handle(new GetSessionCoverageQuery(session.getProjectId(), session.getId())))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.error()).isEqualTo(DiscoveryError.SESSION_NOT_FINISHED));
        verifyNoInteractions(segments, stories);
    }

    @Test
    @DisplayName("A session of another project is not found")
    void should_not_find_a_session_of_another_project() {
        DiscoverySession session = stopped();
        when(sessions.findById(session.getId())).thenReturn(Optional.of(session));

        assertThatThrownBy(() -> handler.handle(new GetSessionCoverageQuery(UUID.randomUUID(), session.getId())))
                .isInstanceOf(EntityNotFoundException.class);
    }
}
