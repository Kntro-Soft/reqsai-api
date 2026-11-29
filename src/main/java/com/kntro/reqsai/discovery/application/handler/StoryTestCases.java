package com.kntro.reqsai.discovery.application.handler;

import com.kntro.reqsai.discovery.application.service.TestCase;

import java.util.List;
import java.util.UUID;

/** The test cases of one story: one per acceptance criterion. */
public record StoryTestCases(UUID storyId, String storyTitle, List<TestCase> cases) {
}
