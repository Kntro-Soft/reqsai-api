package com.kntro.reqsai.discovery.application.query;

import java.util.UUID;

/**
 * Query for how much of a finished session the stories cover, scoped to a
 * project (F4).
 */
public record GetSessionCoverageQuery(UUID projectId, UUID sessionId) {
}
