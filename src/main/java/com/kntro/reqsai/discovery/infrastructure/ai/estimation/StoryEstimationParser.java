package com.kntro.reqsai.discovery.infrastructure.ai.estimation;

import com.kntro.reqsai.discovery.application.port.StoryEstimationResult;
import com.kntro.reqsai.discovery.application.port.StoryEstimationResult.Confidence;
import com.kntro.reqsai.discovery.application.port.UnparseableGenerationException;
import com.kntro.reqsai.discovery.infrastructure.exception.DiscoveryInfrastructureExceptions;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Locale;

/**
 * Reads the model's reply defensively: tolerates code fences and prose around the object, points given as a number
 * or as a numeric string and a missing or unknown confidence. What is not the contract (no JSON object, no integer
 * points, no reason) is an {@link UnparseableGenerationException}. It only reads the structure; whether the points
 * belong to the team's scale is decided by the use case, whatever the provider.
 */
final class StoryEstimationParser {

    static final int REASON_MAX = 500;

    private StoryEstimationParser() {
        throw new UnsupportedOperationException("Utility class - do not instantiate");
    }

    static StoryEstimationResult parse(ObjectMapper mapper, @Nullable String reply) {
        String json = reply == null ? "" : reply.strip();
        int start = json.indexOf('{');
        int end = json.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw unparseable("no JSON object in the reply", null);
        }
        try {
            JsonNode root = mapper.readTree(json.substring(start, end + 1));
            Integer points = points(root.path("suggestedPoints"));
            if (points == null) {
                throw unparseable("the reply has no whole number of points", null);
            }
            String reason = text(root.path("reason"));
            if (reason == null) {
                throw unparseable("the reply has no reason", null);
            }
            return new StoryEstimationResult(points, cut(reason), confidence(text(root.path("confidence"))));
        } catch (JacksonException e) {
            throw unparseable("invalid JSON: " + e.getOriginalMessage(), e);
        }
    }

    private static @Nullable Integer points(@Nullable JsonNode node) {
        if (node == null || !node.isValueNode() || node.isNull()) {
            return null;
        }
        if (node.isNumber()) {
            return node.canConvertToInt() && node.doubleValue() == Math.rint(node.doubleValue())
                    ? node.intValue() : null;
        }
        String text = node.asString();
        if (text == null) {
            return null;
        }
        try {
            return Integer.valueOf(text.strip());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static @Nullable Confidence confidence(@Nullable String value) {
        if (value == null) {
            return null;
        }
        try {
            return Confidence.valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static @Nullable String text(@Nullable JsonNode node) {
        if (node == null || !node.isValueNode() || node.isNull()) {
            return null;
        }
        String value = node.asString();
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static String cut(String reason) {
        String line = reason.replaceAll("\\s+", " ");
        return line.length() <= REASON_MAX ? line : line.substring(0, REASON_MAX - 1).stripTrailing() + "…";
    }

    private static UnparseableGenerationException unparseable(String reason, @Nullable Throwable cause) {
        return DiscoveryInfrastructureExceptions.generationOutputUnparseable("Invalid story estimation: " + reason, cause);
    }
}
