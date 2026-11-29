package com.kntro.reqsai.discovery.infrastructure.ai.followup;

import com.kntro.reqsai.discovery.application.port.SessionFollowUpResult;
import com.kntro.reqsai.discovery.application.port.UnparseableGenerationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Discovery: session follow-up parser")
class SessionFollowUpParserTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    @DisplayName("reads the summary, the decisions and the open questions with their evidence")
    void reads_the_contract() {
        SessionFollowUpResult result = SessionFollowUpParser.parse(MAPPER, """
                {"summary": "Hablamos de reservas.",
                 "decisions": [{"text": "Reservar en línea.", "evidence": "reservar una mesa en línea"}],
                 "openQuestions": [{"text": "¿Cuántas horas?", "evidence": null}]}""");

        assertThat(result.summary()).isEqualTo("Hablamos de reservas.");
        assertThat(result.decisions()).singleElement().satisfies(p -> {
            assertThat(p.text()).isEqualTo("Reservar en línea.");
            assertThat(p.evidence()).isEqualTo("reservar una mesa en línea");
        });
        assertThat(result.openQuestions()).singleElement().satisfies(p -> {
            assertThat(p.text()).isEqualTo("¿Cuántas horas?");
            assertThat(p.evidence()).isNull();
        });
    }

    @Test
    @DisplayName("tolerates fences and prose, points as plain strings, blank items and missing lists")
    void tolerates_loose_replies() {
        SessionFollowUpResult result = SessionFollowUpParser.parse(MAPPER, """
                Aquí está:
                ```json
                {"summary": "Resumen.", "decisions": ["Una decisión", "  ", {"text": ""}, {"text": "Otra"}]}
                ```""");

        assertThat(result.decisions()).extracting(SessionFollowUpResult.Point::text).containsExactly("Una decisión", "Otra");
        assertThat(result.openQuestions()).isEmpty();
    }

    @Test
    @DisplayName("cuts long texts and keeps at most 20 points")
    void bounds_the_reply() {
        StringBuilder many = new StringBuilder();
        for (int i = 0; i < 30; i++) {
            many.append(i == 0 ? "" : ",").append("\"punto ").append(i).append('"');
        }

        SessionFollowUpResult result = SessionFollowUpParser.parse(MAPPER,
                "{\"summary\": \"" + "palabra ".repeat(300) + "\", \"decisions\": [" + many + "]}");

        assertThat(result.summary()).hasSize(SessionFollowUpParser.SUMMARY_MAX).endsWith("…");
        assertThat(result.decisions()).hasSize(SessionFollowUpParser.MAX_POINTS);
    }

    @Test
    @DisplayName("a reply that is not the contract is unparseable, and the error never carries the model's text")
    void rejects_what_is_not_the_contract_without_leaking_text() {
        for (String reply : new String[]{null, "", "no puedo", "{\"summary\": ", "{\"decisions\": []}",
                "{\"summary\": \"  \"}"}) {
            assertThatThrownBy(() -> SessionFollowUpParser.parse(MAPPER, reply))
                    .as("reply: %s", reply)
                    .isInstanceOf(UnparseableGenerationException.class);
        }
        assertThatThrownBy(() -> SessionFollowUpParser.parse(MAPPER, "{\"summary\": \"SECRETO del cliente\" xx"))
                .isInstanceOf(UnparseableGenerationException.class)
                .hasMessageNotContaining("SECRETO");
    }
}
