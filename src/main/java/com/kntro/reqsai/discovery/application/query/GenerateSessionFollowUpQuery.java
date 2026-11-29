package com.kntro.reqsai.discovery.application.query;

import java.util.UUID;

/** Asks the AI to write the follow-up of a session. Scoped to a project: a session outside it is a 404. */
public record GenerateSessionFollowUpQuery(UUID projectId, UUID sessionId) {
}
