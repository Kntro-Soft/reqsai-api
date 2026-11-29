package com.kntro.reqsai.discovery.application.handler;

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
import com.kntro.reqsai.discovery.application.service.SpeakerTranscriptFormatter;
import com.kntro.reqsai.discovery.domain.exception.DiscoveryExceptions;
import com.kntro.reqsai.discovery.domain.model.DiscoverySession;
import com.kntro.reqsai.discovery.domain.model.StoryStatus;
import com.kntro.reqsai.discovery.domain.model.SuggestionStatus;
import com.kntro.reqsai.discovery.domain.model.SuggestionType;
import com.kntro.reqsai.discovery.domain.model.TranscriptSegment;
import com.kntro.reqsai.shared.application.ai.AiFeature;
import com.kntro.reqsai.shared.application.ai.AiQuotaGuard;
import com.kntro.reqsai.shared.application.ai.AiUsageScope;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Writes the follow-up of a meeting with the AI (F5): a summary, the decisions and the questions still open, in the
 * language of the session, for the analyst to review, edit and send to the client by hand. The system sends nothing and
 * stores nothing.
 * <p>
 * The model gets the conversation (the speaker turns when the speakers are known, else the stored transcript, cut to
 * its last {@link #MAX_TRANSCRIPT_CHARS} characters), the titles of the stories the meeting produced and the clarifying
 * questions nobody answered. It must rest every point on the transcript and quote the fragment it relies on; a quote
 * that is not really in the transcript is dropped, so the screen never shows invented evidence.
 * <p>
 * A session without a transcript answers {@code SESSION_WITHOUT_CONTENT} (422) before anything else. After that it
 * behaves like the other explicit AI requests: with no model the answer is {@code REQUIREMENT_GENERATION_FAILED}, with
 * the monthly allowance spent it is {@code AI_QUOTA_EXCEEDED} (402) before any call is made, an unusable reply is asked
 * for once more, and the tokens are metered as {@link AiFeature#SESSION_FOLLOW_UP}.
 * <p>
 * <b>Privacy</b>: the conversation is the client's. Nothing of it (transcript, summary, quotes, titles) is written to a
 * log here: only counts.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class GenerateSessionFollowUpQueryHandler {

    /** Longest conversation sent to the model; a longer one keeps its last part. */
    static final int MAX_TRANSCRIPT_CHARS = 60_000;
    /** Stories given to the model as what the meeting produced. */
    static final int MAX_STORIES = 60;
    /** How many times the model is asked when its reply is not usable. */
    static final int MAX_ATTEMPTS = 2;

    private final DiscoverySessionRepository sessions;
    private final TranscriptSegmentRepository segments;
    private final SessionSpeakerService speakers;
    private final UserStoryRepository stories;
    private final SuggestionRepository suggestions;
    private final SessionFollowUpPort followUp;
    private final AiQuotaGuard quota;

    @Transactional(readOnly = true)
    public SessionFollowUp handle(GenerateSessionFollowUpQuery query) {
        DiscoverySession session = sessions.findById(query.sessionId())
                .filter(s -> s.getProjectId().equals(query.projectId()))
                .orElseThrow(() -> DiscoveryExceptions.sessionNotFound(query.sessionId()));

        String transcript = transcriptOf(session);
        if (transcript.isBlank()) {
            throw DiscoveryExceptions.sessionWithoutContent(session.getId());
        }
        if (!followUp.isAvailable()) {
            throw DiscoveryExceptions.requirementGenerationFailed("The AI follow-up is not available");
        }
        quota.assertAvailable();

        String language = session.getLanguage().value();
        SessionFollowUpRequest request = new SessionFollowUpRequest(language, lastPart(transcript), storiesOf(session),
                pendingQuestionsOf(session));
        SessionFollowUpResult result = AiUsageScope.call(AiFeature.SESSION_FOLLOW_UP, query.projectId(),
                () -> write(request));

        String haystack = normalize(request.transcript());
        List<SessionFollowUp.Point> decisions = checked(result.decisions(), haystack);
        List<SessionFollowUp.Point> questions = checked(result.openQuestions(), haystack);
        log.info("Follow-up of session {} written: transcript {} chars, {} stories, {} open question(s) in; "
                        + "{} decision(s), {} question(s) out", session.getId(), request.transcript().length(),
                request.stories().size(), request.pendingQuestions().size(), decisions.size(), questions.size());
        return new SessionFollowUp(session.getId(), result.summary(), decisions, questions, language);
    }

    private SessionFollowUpResult write(SessionFollowUpRequest request) {
        for (int attempt = 1; ; attempt++) {
            try {
                return followUp.write(request);
            } catch (UnparseableGenerationException e) {
                if (attempt >= MAX_ATTEMPTS) {
                    throw DiscoveryExceptions.requirementGenerationFailed("The follow-up could not be read");
                }
                log.info("Session follow-up: unusable model reply (attempt {}/{})", attempt, MAX_ATTEMPTS);
            }
        }
    }

    /** The conversation: the speaker turns of the final segments, else the stored transcript; blank when there is none. */
    private String transcriptOf(DiscoverySession session) {
        List<TranscriptSegment> finals = segments.findAllBySessionId(session.getId()).stream()
                .filter(TranscriptSegment::isFinal)
                .sorted(Comparator.comparingInt(TranscriptSegment::getSequence))
                .toList();
        if (!finals.isEmpty()) {
            String text = SpeakerTranscriptFormatter.hasSpeakers(finals)
                    ? SpeakerTranscriptFormatter.format(finals, speakers.rosterOf(session.getId()))
                    : String.join("\n", finals.stream().map(TranscriptSegment::getText).toList());
            if (!text.isBlank()) {
                return text.strip();
            }
        }
        String stored = session.getTranscript();
        return stored == null ? "" : stored.strip();
    }

    private List<SessionFollowUpRequest.StoryLine> storiesOf(DiscoverySession session) {
        return stories.findAllBySessionId(session.getId(),
                        PageRequest.of(0, MAX_STORIES, Sort.by(Sort.Direction.ASC, "createdAt")))
                .getContent().stream()
                // A rejected story is something the team declined: it is not part of what the client agreed to.
                .filter(s -> s.getStatus() != StoryStatus.REJECTED)
                .map(s -> new SessionFollowUpRequest.StoryLine(s.getTitle(), s.getStatus().name()))
                .toList();
    }

    private List<String> pendingQuestionsOf(DiscoverySession session) {
        return suggestions.findAllBySessionIdAndStatus(session.getId(), SuggestionStatus.PENDING).stream()
                .filter(s -> s.getType() == SuggestionType.CLARIFYING_QUESTION)
                .map(s -> s.getQuestion())
                .filter(q -> q != null && !q.isBlank())
                .map(String::strip)
                .toList();
    }

    /** A conversation longer than the limit keeps its last part, from the start of a line. */
    static String lastPart(String transcript) {
        if (transcript.length() <= MAX_TRANSCRIPT_CHARS) {
            return transcript;
        }
        String tail = transcript.substring(transcript.length() - MAX_TRANSCRIPT_CHARS);
        int newline = tail.indexOf('\n');
        return newline >= 0 && newline < tail.length() - 1 ? tail.substring(newline + 1) : tail;
    }

    /** Keeps the evidence only when it really is in the conversation; otherwise the point stays, without evidence. */
    private static List<SessionFollowUp.Point> checked(List<SessionFollowUpResult.Point> points, String haystack) {
        return points.stream()
                .map(p -> new SessionFollowUp.Point(p.text(), supported(p.evidence(), haystack) ? p.evidence() : null))
                .toList();
    }

    private static boolean supported(@Nullable String evidence, String haystack) {
        if (evidence == null) {
            return false;
        }
        String needle = normalize(evidence.replaceAll("[…]|\\.{3}", " "));
        return needle.length() >= 8 && haystack.contains(needle);
    }

    /** Lower case, no accents, punctuation as single spaces: so a quote survives the model changing either. */
    static String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9ñ]+", " ").strip();
    }
}
