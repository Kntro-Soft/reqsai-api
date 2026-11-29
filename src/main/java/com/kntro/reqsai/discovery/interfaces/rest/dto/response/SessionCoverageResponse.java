package com.kntro.reqsai.discovery.interfaces.rest.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.util.List;

@Schema(description = "How much of a finished meeting the stories cover and what no story covers")
public record SessionCoverageResponse(

        @Schema(description = "Share of the relevant transcript the stories cover, rounded down; 0 when there is "
                + "nothing relevant", example = "72") int coveragePercent,

        @Schema(description = "Transcript segments that carry content (greetings and filler are left out)", example = "25") int relevantSegments,

        @Schema(description = "How many of the relevant segments a story's source fragment covers", example = "18") int coveredSegments,

        @Schema(description = "The relevant segments no story covers, in meeting order") List<UncoveredSegment> uncovered) {

    @Schema(description = "A relevant transcript segment no story covers")
    public record UncoveredSegment(

            @Schema(description = "Sequence of the segment in the transcript", example = "14") int sequence,

            @Schema(description = "Moment of the meeting (ms from the start of the recording) where it begins", example = "754000") long startMs,

            @Schema(description = "Moment of the meeting (ms from the start of the recording) where it ends", example = "761500") long endMs,

            @Schema(description = "Who said it; null when the transcript has no speaker labels", nullable = true, example = "Ana Torres") @Nullable String speaker,

            @Schema(description = "What was said", example = "También necesitamos avisar al cliente por WhatsApp") String text) {
    }
}
