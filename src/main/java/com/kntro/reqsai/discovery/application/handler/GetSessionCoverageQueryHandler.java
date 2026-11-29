package com.kntro.reqsai.discovery.application.handler;

import com.kntro.reqsai.discovery.application.port.DiscoverySessionRepository;
import com.kntro.reqsai.discovery.application.port.TranscriptSegmentRepository;
import com.kntro.reqsai.discovery.application.port.UserStoryRepository;
import com.kntro.reqsai.discovery.application.query.GetSessionCoverageQuery;
import com.kntro.reqsai.discovery.application.service.QuoteLocator;
import com.kntro.reqsai.discovery.application.service.SessionCoverageCalculator;
import com.kntro.reqsai.discovery.application.service.SessionCoverageCalculator.TimeRange;
import com.kntro.reqsai.discovery.application.service.SessionSpeakerService;
import com.kntro.reqsai.discovery.domain.exception.DiscoveryExceptions;
import com.kntro.reqsai.discovery.domain.model.DiscoverySession;
import com.kntro.reqsai.discovery.domain.model.StorySourceFragment;
import com.kntro.reqsai.discovery.domain.model.TranscriptSegment;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Shows what of a finished meeting no story covers (F4): the share of the
 * relevant transcript the stories' source fragments overlap and the segments
 * none does, so the analyst can see what the client said that never became a
 * story. Reads the fragments the stories already keep (US72); no AI is used and
 * nothing is stored. A session still being captured or processed answers
 * {@code 422 SESSION_NOT_FINISHED}.
 */
@Component
@RequiredArgsConstructor
public class GetSessionCoverageQueryHandler {

    private final DiscoverySessionRepository sessions;
    private final TranscriptSegmentRepository segments;
    private final UserStoryRepository stories;
    private final SessionSpeakerService speakers;

    @Transactional(readOnly = true)
    public SessionCoverage handle(GetSessionCoverageQuery query) {
        DiscoverySession session = sessions.findById(query.sessionId())
                .filter(s -> s.getProjectId().equals(query.projectId()))
                .orElseThrow(() -> DiscoveryExceptions.sessionNotFound(query.sessionId()));
        if (!session.getStatus().isFinished()) {
            throw DiscoveryExceptions.sessionNotFinished(session.getId(), session.getStatus());
        }

        List<TranscriptSegment> finals = segments.findAllBySessionId(session.getId()).stream()
                .filter(TranscriptSegment::isFinal).sorted(Comparator.comparingInt(TranscriptSegment::getSequence))
                .toList();
        List<TimeRange> covered = stories.findSourceFragmentsBySessionId(session.getId()).stream()
                .map(fragment -> rangeOf(fragment, finals)).filter(Objects::nonNull).toList();
        return new SessionCoverage(SessionCoverageCalculator.calculate(finals, covered),
                speakers.rosterOf(session.getId()));
    }

    /**
     * The stretch of the meeting a fragment runs across: from the segment where its
     * quote starts to the one where it ends, looked for in the few segments after
     * the start (as the story's own sources view does). Null when the fragment has
     * no segment or the segment no longer exists.
     */
    private static @Nullable TimeRange rangeOf(StorySourceFragment fragment, List<TranscriptSegment> finals) {
        Integer start = fragment.getSequence();
        if (start == null) {
            return null;
        }
        List<TranscriptSegment> window = finals.stream()
                .filter(s -> s.getSequence() >= start && s.getSequence() < start + QuoteLocator.MAX_SPAN).toList();
        if (window.isEmpty() || window.getFirst().getSequence() != start) {
            return null;
        }
        QuoteLocator.Span span = QuoteLocator.span(fragment.getQuote(), window);
        int end = span != null && span.startSequence() == start ? span.endSequence() : start;
        long endMs = window.stream().filter(s -> s.getSequence() <= end).mapToLong(TranscriptSegment::getEndMs).max()
                .orElse(window.getFirst().getEndMs());
        return new TimeRange(window.getFirst().getStartMs(), endMs);
    }
}
