package com.kntro.reqsai.discovery.interfaces.rest.mappers.response;

import com.kntro.reqsai.discovery.application.handler.SessionFollowUp;
import com.kntro.reqsai.discovery.interfaces.rest.dto.response.SessionFollowUpResponse;

import java.util.List;

public final class SessionFollowUpResponseMapper {

    private SessionFollowUpResponseMapper() {
    }

    public static SessionFollowUpResponse toResponse(SessionFollowUp followUp) {
        return new SessionFollowUpResponse(followUp.summary(), points(followUp.decisions()),
                points(followUp.openQuestions()), followUp.language());
    }

    private static List<SessionFollowUpResponse.PointResponse> points(List<SessionFollowUp.Point> points) {
        return points.stream()
                .map(p -> new SessionFollowUpResponse.PointResponse(p.text(), p.evidence()))
                .toList();
    }
}
