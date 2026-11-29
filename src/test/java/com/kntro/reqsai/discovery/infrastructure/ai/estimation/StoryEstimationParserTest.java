package com.kntro.reqsai.discovery.infrastructure.ai.estimation;

import com.kntro.reqsai.discovery.application.port.StoryEstimationResult;
import com.kntro.reqsai.discovery.application.port.StoryEstimationResult.Confidence;
import com.kntro.reqsai.discovery.application.port.UnparseableGenerationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Discovery: story estimation parser")
class StoryEstimationParserTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    @DisplayName("reads the points, the reason and the confidence")
    void reads_the_contract() {
        StoryEstimationResult result = StoryEstimationParser.parse(MAPPER,
                "{\"suggestedPoints\": 8, \"reason\": \"Parecida a otra de 8.\", \"confidence\": \"high\"}");

        assertThat(result.suggestedPoints()).isEqualTo(8);
        assertThat(result.reason()).isEqualTo("Parecida a otra de 8.");
        assertThat(result.confidence()).isEqualTo(Confidence.HIGH);
    }

    @Test
    @DisplayName("tolerates prose around the object, points as a numeric string and a missing or unknown confidence")
    void tolerates_loose_replies() {
        StoryEstimationResult wrapped = StoryEstimationParser.parse(MAPPER,
                "Claro:\n{\"suggestedPoints\": \"5\", \"reason\": \"ok\"}\nSuerte");
        StoryEstimationResult unknown = StoryEstimationParser.parse(MAPPER,
                "{\"suggestedPoints\": 3, \"reason\": \"ok\", \"confidence\": \"muy alta\"}");

        assertThat(wrapped.suggestedPoints()).isEqualTo(5);
        assertThat(wrapped.confidence()).isNull();
        assertThat(unknown.confidence()).isNull();
    }

    @Test
    @DisplayName("passes a value outside the scale through (the use case checks the scale) but not a non-integer")
    void leaves_the_scale_to_the_use_case() {
        assertThat(StoryEstimationParser.parse(MAPPER, "{\"suggestedPoints\": 4, \"reason\": \"r\"}")
                .suggestedPoints()).isEqualTo(4);

        assertThatThrownBy(() -> StoryEstimationParser.parse(MAPPER, "{\"suggestedPoints\": 2.5, \"reason\": \"r\"}"))
                .isInstanceOf(UnparseableGenerationException.class);
        assertThatThrownBy(() -> StoryEstimationParser.parse(MAPPER, "{\"suggestedPoints\": \"cinco\", \"reason\": \"r\"}"))
                .isInstanceOf(UnparseableGenerationException.class);
    }

    @Test
    @DisplayName("a reply that is not the contract is unparseable: no JSON, invalid JSON, no points, no reason")
    void rejects_what_is_not_the_contract() {
        for (String reply : new String[]{null, "", "no tengo idea", "{\"suggestedPoints\": ",
                "{\"reason\": \"sin puntos\"}", "{\"suggestedPoints\": 5}", "{\"suggestedPoints\": 5, \"reason\": \"  \"}",
                "{\"suggestedPoints\": [5], \"reason\": \"r\"}"}) {
            assertThatThrownBy(() -> StoryEstimationParser.parse(MAPPER, reply))
                    .as("reply: %s", reply)
                    .isInstanceOf(UnparseableGenerationException.class);
        }
    }

    @Test
    @DisplayName("a very long reason is cut")
    void cuts_a_long_reason() {
        StoryEstimationResult result = StoryEstimationParser.parse(MAPPER,
                "{\"suggestedPoints\": 5, \"reason\": \"" + "palabra ".repeat(200) + "\"}");

        assertThat(result.reason()).hasSize(StoryEstimationParser.REASON_MAX).endsWith("…");
    }
}
