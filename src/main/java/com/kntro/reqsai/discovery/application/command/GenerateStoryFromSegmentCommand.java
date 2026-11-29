package com.kntro.reqsai.discovery.application.command;

import java.util.UUID;

/**
 * Ask the AI for a draft story from one transcript segment of a finished
 * session (F4).
 */
public record GenerateStoryFromSegmentCommand(UUID projectId, UUID sessionId, int sequence) {
}
