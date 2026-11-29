package com.kntro.reqsai.discovery.interfaces.rest.mappers.response;

import com.kntro.reqsai.discovery.application.handler.SessionCoverage;
import com.kntro.reqsai.discovery.domain.model.SpeakerRoster;
import com.kntro.reqsai.discovery.domain.model.TranscriptSegment;
import com.kntro.reqsai.discovery.interfaces.rest.dto.response.SessionCoverageResponse;

public final class SessionCoverageResponseMapper {

    private SessionCoverageResponseMapper() {
    }

    public static SessionCoverageResponse toResponse(SessionCoverage result) {
        var coverage = result.coverage();
        return new SessionCoverageResponse(coverage.coveragePercent(), coverage.relevantSegments(),
                coverage.coveredSegments(),
                coverage.uncovered().stream().map(s -> toSegment(s, result.roster())).toList());
    }

    private static SessionCoverageResponse.UncoveredSegment toSegment(TranscriptSegment segment, SpeakerRoster roster) {
        String speaker = roster.find(segment.getSpeakerLabel()).map(SpeakerRoster.Speaker::name).orElse(null);
        return new SessionCoverageResponse.UncoveredSegment(segment.getSequence(), segment.getStartMs(),
                segment.getEndMs(), speaker, segment.getText());
    }
}
