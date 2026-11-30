package com.kntro.reqsai.discovery.application.query;

import java.util.UUID;

/** Asks the AI to suggest the points of a story. Scoped to a project: a story outside it is a 404. */
public record EstimateStoryQuery(UUID projectId, UUID storyId) {
}
