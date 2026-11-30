package com.kntro.reqsai.discovery.application.service;

import com.kntro.reqsai.discovery.domain.model.TranscriptSegment;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Works out how much of a meeting the stories cover (F4): which relevant
 * transcript segments some story's source fragment overlaps and which it does
 * not. Rule-based, no AI.
 *
 * <p>
 * Two rules, both constants so they can be tuned in one place:
 * <ul>
 * <li><b>Covered</b>: a segment is covered when the time ranges of the stories'
 * source fragments overlap at least {@link #OVERLAP_THRESHOLD} of its duration
 * (a segment with no duration is covered when its start falls inside a
 * range).</li>
 * <li><b>Trivial</b>: greetings, farewells and filler are not counted, neither
 * as covered nor as missing ({@link #isTrivial(String)}): a segment with fewer
 * than {@link #MIN_WORDS} words, a short one that holds a greeting phrase, one
 * made only of filler words, or one that is mostly questions (the interviewer
 * asking, not the client stating a requirement).</li>
 * </ul>
 * The percentage is over the relevant segments, rounded down so 100 % always
 * means nothing is missing.
 */
public final class SessionCoverageCalculator {

    /**
     * Share of a segment's duration a fragment must overlap for the segment to
     * count as covered.
     */
    public static final double OVERLAP_THRESHOLD = 0.5;

    /** Segments with fewer words are trivial. */
    public static final int MIN_WORDS = 4;

    /**
     * A segment of up to this many words that holds a greeting phrase is trivial.
     */
    public static final int GREETING_MAX_WORDS = 8;

    private static final Set<String> GREETING_PHRASES = Set.of("hola", "buenos dias", "buenas tardes", "buenas noches",
            "hasta luego", "hasta pronto", "nos vemos", "mucho gusto", "un gusto", "gracias", "muchas gracias",
            "que tal", "como estan", "hello", "good morning", "good afternoon", "good evening", "goodbye", "see you",
            "thank you", "thanks");

    private static final Set<String> FILLER_WORDS = Set.of("eh", "em", "mm", "mmm", "ajá", "aja", "ok", "okay", "vale",
            "bueno", "claro", "si", "sí", "no", "ya", "perfecto", "listo", "entiendo", "entonces", "pues", "este",
            "osea", "o", "sea", "bien", "genial", "uh", "um", "uhm", "hmm", "yeah", "yes", "right", "well", "so",
            "like", "sure", "great", "gracias");

    private SessionCoverageCalculator() {
        throw new UnsupportedOperationException("Utility class - do not instantiate");
    }

    /**
     * A stretch of the meeting, in milliseconds from its start, that a story's
     * fragment covers.
     */
    public record TimeRange(long startMs, long endMs) {
    }

    /**
     * The coverage of a transcript.
     *
     * @param coveragePercent
     *            covered over relevant segments, rounded down; 0 when there is
     *            nothing relevant
     * @param relevantSegments
     *            the non-trivial segments
     * @param coveredSegments
     *            how many of them some fragment covers
     * @param uncovered
     *            the relevant segments no fragment covers, in meeting order
     */
    public record Coverage(int coveragePercent, int relevantSegments, int coveredSegments,
            List<TranscriptSegment> uncovered) {
    }

    /**
     * {@code segments} are the final segments of the session; {@code covered} the
     * ranges the stories point at.
     */
    public static Coverage calculate(List<TranscriptSegment> segments, List<TimeRange> covered) {
        List<TranscriptSegment> relevant = segments.stream().filter(TranscriptSegment::isFinal)
                .filter(s -> !isTrivial(s.getText()))
                .sorted(java.util.Comparator.comparingInt(TranscriptSegment::getSequence)).toList();
        List<TranscriptSegment> uncovered = relevant.stream().filter(s -> !isCovered(s, covered)).toList();
        int coveredCount = relevant.size() - uncovered.size();
        int percent = relevant.isEmpty() ? 0 : (int) (coveredCount * 100L / relevant.size());
        return new Coverage(percent, relevant.size(), coveredCount, uncovered);
    }

    /**
     * True when the ranges overlap at least {@link #OVERLAP_THRESHOLD} of the
     * segment.
     */
    static boolean isCovered(TranscriptSegment segment, List<TimeRange> ranges) {
        long duration = segment.getEndMs() - segment.getStartMs();
        for (TimeRange range : ranges) {
            if (duration <= 0) {
                if (range.startMs() <= segment.getStartMs() && segment.getStartMs() <= range.endMs())
                    return true;
                continue;
            }
            long overlap = Math.min(range.endMs(), segment.getEndMs())
                    - Math.max(range.startMs(), segment.getStartMs());
            if (overlap > 0 && (double) overlap / duration >= OVERLAP_THRESHOLD)
                return true;
        }
        return false;
    }

    /** True for greetings, farewells and filler, which carry no requirement. */
    public static boolean isTrivial(String text) {
        String normalized = normalize(text);
        if (normalized.isBlank())
            return true;
        if (isMostlyQuestions(text))
            return true;
        String[] words = normalized.split(" ");
        if (words.length < MIN_WORDS)
            return true;
        if (words.length <= GREETING_MAX_WORDS) {
            String padded = " " + normalized + " ";
            if (GREETING_PHRASES.stream().anyMatch(phrase -> padded.contains(" " + phrase + " ")))
                return true;
        }
        for (String word : words) {
            if (!FILLER_WORDS.contains(word))
                return false;
        }
        return true;
    }

    /**
     * True when more than half of the words of the segment sit in sentences that
     * end in a question mark: the interviewer asking, which states no requirement.
     */
    static boolean isMostlyQuestions(String text) {
        int total = 0;
        int inQuestions = 0;
        for (String sentence : text.strip().split("(?<=[.!?…])\\s+")) {
            String trimmed = sentence.strip();
            if (trimmed.isEmpty())
                continue;
            int words = trimmed.split("\\s+").length;
            total += words;
            if (trimmed.endsWith("?"))
                inQuestions += words;
        }
        return total > 0 && inQuestions * 2 > total;
    }

    private static String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9ñ]+", " ").strip();
    }
}
