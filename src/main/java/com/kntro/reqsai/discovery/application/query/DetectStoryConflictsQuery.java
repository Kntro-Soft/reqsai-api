package com.kntro.reqsai.discovery.application.query;

import java.util.UUID;

/** Asks the AI whether the stories most like this one duplicate or contradict it. A story outside the project is a 404. */
public record DetectStoryConflictsQuery(UUID projectId, UUID storyId) {
}
