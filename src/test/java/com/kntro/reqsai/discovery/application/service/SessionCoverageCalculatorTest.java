package com.kntro.reqsai.discovery.application.service;

import com.kntro.reqsai.discovery.application.service.SessionCoverageCalculator.Coverage;
import com.kntro.reqsai.discovery.application.service.SessionCoverageCalculator.TimeRange;
import com.kntro.reqsai.discovery.domain.model.TranscriptSegment;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Application: Session coverage calculator")
class SessionCoverageCalculatorTest {

    private static final UUID SESSION = UUID.randomUUID();

    private static TranscriptSegment segment(int sequence, String text, long startMs, long endMs) {
        return new TranscriptSegment(SESSION, sequence, "0", text, startMs, endMs, true);
    }

    @Test
    @DisplayName("a segment is covered when a fragment overlaps at least half of it, and the percentage counts relevant segments only")
    void should_count_overlapped_segments_as_covered() {
        List<TranscriptSegment> segments = List.of(
                segment(1, "Necesito que el comensal reserve una mesa en línea", 0, 4_000),
                segment(2, "También queremos avisar al cliente por WhatsApp", 4_000, 8_000),
                segment(3, "Y el gerente quiere ver el reporte de ventas", 8_000, 12_000),
                segment(4, "Hola, buenos días a todos", 12_000, 13_000));

        Coverage coverage = SessionCoverageCalculator.calculate(segments, List.of(new TimeRange(0, 4_000)));

        assertThat(coverage.relevantSegments()).isEqualTo(3);
        assertThat(coverage.coveredSegments()).isEqualTo(1);
        assertThat(coverage.coveragePercent()).isEqualTo(33);
        assertThat(coverage.uncovered()).extracting(TranscriptSegment::getSequence).containsExactly(2, 3);
    }

    @Test
    @DisplayName("overlap exactly at the threshold covers the segment; just below it does not")
    void should_apply_the_overlap_threshold_at_the_border() {
        TranscriptSegment seg = segment(1, "Necesito que el comensal reserve una mesa en línea", 0, 10_000);

        Coverage exactlyHalf = SessionCoverageCalculator.calculate(List.of(seg), List.of(new TimeRange(0, 5_000)));
        Coverage belowHalf = SessionCoverageCalculator.calculate(List.of(seg), List.of(new TimeRange(0, 4_999)));

        assertThat(exactlyHalf.coveredSegments()).isEqualTo(1);
        assertThat(belowHalf.coveredSegments()).isZero();
        assertThat(belowHalf.uncovered()).hasSize(1);
    }

    @Test
    @DisplayName("two fragments that each overlap a quarter do not add up: the rule is per range")
    void should_not_add_up_partial_overlaps() {
        TranscriptSegment seg = segment(1, "Necesito que el comensal reserve una mesa en línea", 0, 10_000);

        Coverage coverage = SessionCoverageCalculator.calculate(List.of(seg),
                List.of(new TimeRange(0, 2_500), new TimeRange(7_500, 10_000)));

        assertThat(coverage.coveredSegments()).isZero();
    }

    @Test
    @DisplayName("a segment with no duration is covered when its start falls inside a range")
    void should_cover_an_instant_segment_inside_a_range() {
        TranscriptSegment seg = segment(1, "Necesito que el comensal reserve una mesa en línea", 3_000, 3_000);

        assertThat(
                SessionCoverageCalculator.calculate(List.of(seg), List.of(new TimeRange(0, 4_000))).coveredSegments())
                .isEqualTo(1);
        assertThat(SessionCoverageCalculator.calculate(List.of(seg), List.of(new TimeRange(4_000, 5_000)))
                .coveredSegments()).isZero();
    }

    @Test
    @DisplayName("a session without stories is 0 % and every relevant segment is uncovered")
    void should_report_zero_percent_when_nothing_is_covered() {
        List<TranscriptSegment> segments = List.of(
                segment(1, "Necesito que el comensal reserve una mesa en línea", 0, 4_000),
                segment(2, "La reserva se paga por adelantado con tarjeta.", 4_000, 6_000),
                segment(3, "Sí, con tarjeta.", 6_000, 7_000));

        Coverage coverage = SessionCoverageCalculator.calculate(segments, List.of());

        assertThat(coverage.coveragePercent()).isZero();
        assertThat(coverage.relevantSegments()).isEqualTo(2);
        assertThat(coverage.uncovered()).extracting(TranscriptSegment::getSequence).containsExactly(1, 2);
    }

    @Test
    @DisplayName("an empty session, or one with only trivial segments, has nothing relevant and reports 0 %")
    void should_report_nothing_relevant_for_an_empty_or_trivial_session() {
        Coverage empty = SessionCoverageCalculator.calculate(List.of(), List.of());
        Coverage trivial = SessionCoverageCalculator.calculate(
                List.of(segment(1, "Hola, buenos días", 0, 1_000), segment(2, "Mmm ok", 1_000, 2_000)), List.of());

        assertThat(empty.relevantSegments()).isZero();
        assertThat(empty.coveragePercent()).isZero();
        assertThat(empty.uncovered()).isEmpty();
        assertThat(trivial.relevantSegments()).isZero();
        assertThat(trivial.uncovered()).isEmpty();
    }

    @Test
    @DisplayName("full coverage is 100 %, and it is rounded down so 100 never hides a missing segment")
    void should_round_down_the_percentage() {
        List<TranscriptSegment> segments = new java.util.ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            segments.add(
                    segment(i, "Necesito que el comensal reserve la mesa número " + i, (i - 1) * 1_000L, i * 1_000L));
        }

        assertThat(SessionCoverageCalculator.calculate(segments, List.of(new TimeRange(0, 3_000))).coveragePercent())
                .isEqualTo(100);
        assertThat(SessionCoverageCalculator.calculate(segments, List.of(new TimeRange(0, 2_000))).coveragePercent())
                .isEqualTo(66);
    }

    @Test
    @DisplayName("partial (non final) segments are ignored")
    void should_ignore_partial_segments() {
        TranscriptSegment partial = new TranscriptSegment(SESSION, 0, "0", "Necesito que el comensal reserve una mesa",
                0, 1_000, false);

        assertThat(SessionCoverageCalculator.calculate(List.of(partial), List.of()).relevantSegments()).isZero();
    }

    @Test
    @DisplayName("greetings, farewells, filler and very short segments are trivial; requirements are not")
    void should_classify_trivial_segments() {
        assertThat(SessionCoverageCalculator.isTrivial("Hola, buenos días a todos")).isTrue();
        assertThat(SessionCoverageCalculator.isTrivial("Muchas gracias, hasta luego")).isTrue();
        assertThat(SessionCoverageCalculator.isTrivial("Sí, claro")).isTrue();
        assertThat(SessionCoverageCalculator.isTrivial("ok ok perfecto vale entiendo")).isTrue();
        assertThat(SessionCoverageCalculator.isTrivial("Thanks, see you tomorrow")).isTrue();
        assertThat(SessionCoverageCalculator.isTrivial("   ")).isTrue();
        assertThat(SessionCoverageCalculator.isTrivial("Necesitamos pagar la reserva con tarjeta")).isFalse();
        assertThat(SessionCoverageCalculator
                .isTrivial("Hola, el gerente necesita ver el reporte de ventas del mes antes de las nueve")).isFalse();
    }

    @Test
    @DisplayName("the interviewer's questions are trivial: they ask for a requirement, they do not state one")
    void should_treat_questions_as_trivial() {
        assertThat(SessionCoverageCalculator.isTrivial("¿Qué pasa cuando el turno ya está lleno?")).isTrue();
        assertThat(SessionCoverageCalculator.isTrivial(
                "Buenas tardes, Rosa. Gracias por tu tiempo. Cuéntame, ¿cómo reciben hoy las reservas en La Tradición?"))
                .isTrue();
        assertThat(SessionCoverageCalculator.isTrivial("What happens when the shift is already full for tonight?"))
                .isTrue();
        assertThat(SessionCoverageCalculator
                .isTrivial("What happens when the shift is full is that we lose guests every single weekend."))
                .isFalse();
    }

    @Test
    @DisplayName("a statement stays relevant even when it holds a short question")
    void should_keep_statements_with_a_short_question() {
        assertThat(SessionCoverageCalculator.isTrivial(
                "Perdemos clientes cuando el turno se llena y nadie les avisa nada. ¿Se entiende?")).isFalse();
        assertThat(SessionCoverageCalculator.isMostlyQuestions("Necesitamos ver las mesas libres en una pantalla."))
                .isFalse();
    }
}
