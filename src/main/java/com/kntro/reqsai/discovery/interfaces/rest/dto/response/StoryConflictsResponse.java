package com.kntro.reqsai.discovery.interfaces.rest.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.UUID;

@Schema(description = "How the stories of the backlog most like a story relate to it, as the AI classified them. "
        + "Nothing is stored and nothing is blocked: the analyst decides.")
public record StoryConflictsResponse(

        @Schema(description = "Story under review", example = "019756a0-1234-7abc-8def-000000000010")
        UUID storyId,

        @Schema(description = "How many stories were compared, at most 5; 0 when none is like this one (the model "
                + "is not called)", example = "3")
        int compared,

        @Schema(description = "One per compared story, nearest first")
        List<ConflictItemResponse> items
) {

    @Schema(description = "A compared story and how it relates to the one under review")
    public record ConflictItemResponse(

            @Schema(description = "The compared story", example = "019756a0-1234-7abc-8def-000000000011")
            UUID storyId,

            @Schema(description = "Title of the compared story", example = "Cancelar una reserva hasta 24 horas antes")
            String title,

            @Schema(description = "DUPLICADA, CONTRADICTORIA, COMPLEMENTARIA or SIN_RELACION",
                    allowableValues = {"DUPLICADA", "CONTRADICTORIA", "COMPLEMENTARIA", "SIN_RELACION"},
                    example = "CONTRADICTORIA")
            String relation,

            @Schema(description = "One sentence that says why, in the language of the story; may be empty for "
                    + "SIN_RELACION", example = "Esta permite cancelar hasta 24 horas antes y la otra hasta 2 horas antes.")
            String explanation,

            @Schema(description = "Cosine similarity with the story under review, 0 to 1", example = "0.88")
            double similarity
    ) {
    }
}
