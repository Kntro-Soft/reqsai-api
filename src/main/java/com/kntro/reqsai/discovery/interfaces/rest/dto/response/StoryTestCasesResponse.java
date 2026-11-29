package com.kntro.reqsai.discovery.interfaces.rest.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.UUID;

@Schema(description = "The test cases derived from the acceptance criteria of a story: a starting point for the "
        + "team to review, not a finished test plan")
public record StoryTestCasesResponse(

        @Schema(description = "Story the cases come from", example = "019756a0-1234-7abc-8def-000000000010")
        UUID storyId,

        @Schema(description = "Title of the story", example = "Reservar una mesa en línea")
        String storyTitle,

        @Schema(description = "One test case per acceptance criterion, in the order the criteria were written")
        List<TestCaseResponse> items
) {

    @Schema(description = "A test case derived from one acceptance criterion")
    public record TestCaseResponse(

            @Schema(description = "Acceptance criterion it comes from", example = "019756a0-1234-7abc-8def-000000000020")
            UUID criterionId,

            @Schema(description = "Position of the case in its story, from 1", example = "1")
            int number,

            @Schema(description = "The criterion's scenario, or the story title and its number when it has none",
                    example = "Camino feliz")
            String title,

            @Schema(description = "What must hold first (the criterion's Given), one item per line",
                    example = "[\"hay mesas libres\"]")
            List<String> preconditions,

            @Schema(description = "What is done (the criterion's When), one item per line",
                    example = "[\"el comensal reserva una mesa\"]")
            List<String> steps,

            @Schema(description = "What must happen (the criterion's Then)", example = "recibe una confirmación")
            String expectedResult
    ) {
    }
}
