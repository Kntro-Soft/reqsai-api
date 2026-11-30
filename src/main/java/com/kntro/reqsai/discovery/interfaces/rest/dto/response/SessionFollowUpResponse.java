package com.kntro.reqsai.discovery.interfaces.rest.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.util.List;

@Schema(description = "The follow-up of a meeting the AI wrote for the analyst to review, edit and send to the client "
        + "by hand: a summary, what was decided and what is still open. Nothing is stored or sent.")
public record SessionFollowUpResponse(

        @Schema(description = "A short paragraph of what the meeting covered", example = "Hablamos de cómo el comensal "
                + "reserva una mesa en línea y de cómo se avisa al restaurante.")
        String summary,

        @Schema(description = "What was agreed or clearly asked for, each resting on the transcript")
        List<PointResponse> decisions,

        @Schema(description = "What the client still has to answer or confirm, written as questions to the client")
        List<PointResponse> openQuestions,

        @Schema(description = "BCP-47 tag of the session: the language the follow-up is written in", example = "es-PE")
        String language
) {

    @Schema(description = "A decision or an open question")
    public record PointResponse(

            @Schema(description = "The decision, or the question addressed to the client",
                    example = "¿Con cuántas horas de anticipación se puede cancelar una reserva?")
            String text,

            @Schema(description = "Fragment of the conversation it rests on; null when the model gave none or it is "
                    + "not in the transcript", nullable = true,
                    example = "no sé si se podrá cancelar hasta el mismo día")
            @Nullable String evidence
    ) {
    }
}
