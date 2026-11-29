package com.kntro.reqsai.discovery.infrastructure.ai.conflicts;

import com.kntro.reqsai.discovery.application.port.StoryConflictResult;
import com.kntro.reqsai.discovery.application.port.UnparseableGenerationException;
import com.kntro.reqsai.discovery.domain.model.StoryRelation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Discovery: story conflict parser")
class StoryConflictParserTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    @DisplayName("reads each verdict with its candidate, relation and explanation")
    void reads_the_contract() {
        StoryConflictResult result = StoryConflictParser.parse(MAPPER, """
                {"items": [
                  {"candidate": 1, "relation": "CONTRADICTORIA", "explanation": "Chocan los plazos."},
                  {"candidate": 2, "relation": "SIN_RELACION", "explanation": ""}]}""");

        assertThat(result.verdicts()).hasSize(2);
        assertThat(result.verdicts().getFirst().candidate()).isEqualTo(1);
        assertThat(result.verdicts().getFirst().relation()).isEqualTo(StoryRelation.CONTRADICTORIA);
        assertThat(result.verdicts().getFirst().explanation()).isEqualTo("Chocan los plazos.");
        assertThat(result.verdicts().get(1).relation()).isEqualTo(StoryRelation.SIN_RELACION);
        assertThat(result.verdicts().get(1).explanation()).isEmpty();
    }

    @Test
    @DisplayName("tolerates prose and fences, a bare array, the candidate as a string and an unknown relation")
    void tolerates_loose_replies() {
        StoryConflictResult fenced = StoryConflictParser.parse(MAPPER,
                "Aquí va:\n```json\n{\"items\": [{\"candidate\": \"[2]\", \"relation\": \"duplicada\", "
                        + "\"explanation\": \"Es lo mismo.\"}]}\n```");
        StoryConflictResult bare = StoryConflictParser.parse(MAPPER,
                "[{\"candidate\": 1, \"relation\": \"quién sabe\", \"explanation\": \"x\"}]");

        assertThat(fenced.verdicts().getFirst().candidate()).isEqualTo(2);
        assertThat(fenced.verdicts().getFirst().relation()).isEqualTo(StoryRelation.DUPLICADA);
        assertThat(bare.verdicts().getFirst().relation()).isEqualTo(StoryRelation.SIN_RELACION);
    }

    @Test
    @DisplayName("a candidate classified twice keeps the first verdict, and a verdict without a candidate is skipped")
    void keeps_the_first_verdict_per_candidate() {
        StoryConflictResult result = StoryConflictParser.parse(MAPPER, """
                {"items": [
                  {"candidate": 1, "relation": "CONTRADICTORIA", "explanation": "a"},
                  {"candidate": 1, "relation": "DUPLICADA", "explanation": "b"},
                  {"relation": "DUPLICADA", "explanation": "sin candidato"}]}""");

        assertThat(result.verdicts()).hasSize(1);
        assertThat(result.verdicts().getFirst().relation()).isEqualTo(StoryRelation.CONTRADICTORIA);
    }

    @Test
    @DisplayName("an empty list is a valid reply, and a long explanation is cut")
    void accepts_an_empty_list_and_cuts_long_explanations() {
        assertThat(StoryConflictParser.parse(MAPPER, "{\"items\": []}").verdicts()).isEmpty();

        StoryConflictResult cut = StoryConflictParser.parse(MAPPER, "{\"items\": [{\"candidate\": 1, "
                + "\"relation\": \"DUPLICADA\", \"explanation\": \"" + "palabra ".repeat(100) + "\"}]}");
        assertThat(cut.verdicts().getFirst().explanation()).hasSize(StoryConflictParser.EXPLANATION_MAX).endsWith("…");
    }

    @Test
    @DisplayName("a reply that is not the contract is unparseable: no JSON, invalid JSON, no list, a verdict that is not an object")
    void rejects_what_is_not_the_contract() {
        for (String reply : new String[]{null, "", "no encontré nada", "{\"items\": [", "{\"foo\": 1}",
                "{\"items\": \"nada\"}", "{\"items\": [\"uno\"]}"}) {
            assertThatThrownBy(() -> StoryConflictParser.parse(MAPPER, reply))
                    .as("reply: %s", reply)
                    .isInstanceOf(UnparseableGenerationException.class);
        }
    }
}
