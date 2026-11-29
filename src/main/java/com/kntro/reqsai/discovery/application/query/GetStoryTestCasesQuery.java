package com.kntro.reqsai.discovery.application.query;

import java.util.UUID;

/** Query for the test cases derived from the acceptance criteria of one story (F6). */
public record GetStoryTestCasesQuery(UUID projectId, UUID storyId) {
}
