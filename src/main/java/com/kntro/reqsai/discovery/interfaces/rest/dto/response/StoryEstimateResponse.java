package com.kntro.reqsai.discovery.interfaces.rest.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.UUID;

@Schema(description = "The story points the AI suggests for a story: a value of the team's scale with the reason "
        + "and the similar estimated stories it was calibrated against. The story is not changed.")
public record StoryEstimateResponse(

        @Schema(description = "Story that was estimated", example = "019756a0-1234-7abc-8def-000000000010")
        UUID storyId,

        @Schema(description = "A value of the scale 1, 2, 3, 5, 8, 13, 21", example = "5")
        int suggestedPoints,

        @Schema(description = "Why, in a sentence or two, in the language of the story",
                example = "Es parecida a «Reservar una mesa» (5), pero suma el pago con tarjeta.")
        String reason,

        @Schema(description = "How much the suggestion can be trusted; LOW when the project has no similar story "
                + "with points", allowableValues = {"LOW", "MEDIUM", "HIGH"}, example = "MEDIUM")
        String confidence,

        @Schema(description = "Similar stories of the project that already have points, nearest first (up to 3)")
        List<SimilarStoryResponse> similarStories,

        @Schema(description = "True from 13 points: the story is too big to build as one and should be split",
                example = "false")
        boolean splitRecommended
) {

    @Schema(description = "A similar story that already has points, used as reference")
    public record SimilarStoryResponse(

            @Schema(description = "Story identifier", example = "019756a0-1234-7abc-8def-000000000011")
            UUID id,

            @Schema(description = "Title of the story", example = "Reservar una mesa en línea")
            String title,

            @Schema(description = "Points the team gave it", example = "5")
            int points,

            @Schema(description = "Cosine similarity with the estimated story, 0 to 1", example = "0.82")
            double similarity
    ) {
    }
}
