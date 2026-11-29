package com.kntro.reqsai.discovery.infrastructure.ai.followup;

import com.kntro.reqsai.discovery.application.port.SessionFollowUpResult;
import com.kntro.reqsai.discovery.application.port.UnparseableGenerationException;
import com.kntro.reqsai.discovery.infrastructure.exception.DiscoveryInfrastructureExceptions;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads the model's reply defensively: tolerates code fences and prose around the object, points given as plain
 * strings instead of objects and a missing evidence. What is not the contract (no JSON object, no summary) is an
 * {@link UnparseableGenerationException}. Its messages never carry the model's text, which is the client's
 * conversation: only what part of the contract was missing. Whether the evidence is really in the transcript is
 * checked by the use case.
 */
final class SessionFollowUpParser {

    static final int SUMMARY_MAX = 1_000;
    static final int POINT_MAX = 500;
    static final int EVIDENCE_MAX = 300;
    static final int MAX_POINTS = 20;

    private SessionFollowUpParser() {
        throw new UnsupportedOperationException("Utility class - do not instantiate");
    }

    static SessionFollowUpResult parse(ObjectMapper mapper, @Nullable String reply) {
        String json = reply == null ? "" : reply.strip();
        int start = json.indexOf('{');
        int end = json.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw unparseable("no JSON object in the reply");
        }
        try {
            JsonNode root = mapper.readTree(json.substring(start, end + 1));
            String summary = text(root.path("summary"));
            if (summary == null) {
                throw unparseable("the reply has no summary");
            }
            return new SessionFollowUpResult(cut(summary, SUMMARY_MAX), points(root.path("decisions")),
                    points(root.path("openQuestions")));
        } catch (JacksonException e) {
            throw unparseable("the reply is not valid JSON");
        }
    }

    private static List<SessionFollowUpResult.Point> points(@Nullable JsonNode node) {
        List<SessionFollowUpResult.Point> points = new ArrayList<>();
        if (node == null || !node.isArray()) {
            return points;
        }
        for (JsonNode item : node) {
            if (points.size() >= MAX_POINTS) {
                break;
            }
            String text = item.isObject() ? text(item.path("text")) : text(item);
            if (text == null) {
                continue;
            }
            String evidence = item.isObject() ? text(item.path("evidence")) : null;
            points.add(new SessionFollowUpResult.Point(cut(text, POINT_MAX),
                    evidence == null ? null : cut(evidence, EVIDENCE_MAX)));
        }
        return points;
    }

    private static @Nullable String text(@Nullable JsonNode node) {
        if (node == null || !node.isValueNode() || node.isNull()) {
            return null;
        }
        String value = node.asString();
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static String cut(String value, int max) {
        String line = value.replaceAll("\\s+", " ");
        return line.length() <= max ? line : line.substring(0, max - 1).stripTrailing() + "…";
    }

    private static UnparseableGenerationException unparseable(String reason) {
        return DiscoveryInfrastructureExceptions.generationOutputUnparseable("Invalid follow-up: " + reason, null);
    }
}
