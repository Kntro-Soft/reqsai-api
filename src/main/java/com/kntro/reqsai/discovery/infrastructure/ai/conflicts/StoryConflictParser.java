package com.kntro.reqsai.discovery.infrastructure.ai.conflicts;

import com.kntro.reqsai.discovery.application.port.StoryConflictResult;
import com.kntro.reqsai.discovery.application.port.UnparseableGenerationException;
import com.kntro.reqsai.discovery.domain.model.StoryRelation;
import com.kntro.reqsai.discovery.infrastructure.exception.DiscoveryInfrastructureExceptions;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads the model's reply defensively: tolerates code fences and prose around the object, a bare array instead of
 * {@code items}, the candidate given as a number or a numeric string, and an unknown relation (which counts as
 * {@code SIN_RELACION}, the safe side). A candidate classified twice keeps its first verdict. What is not the contract
 * (no JSON, no list of verdicts) is an {@link UnparseableGenerationException}. Whether the candidates exist is decided
 * by the use case, which knows how many were compared.
 */
final class StoryConflictParser {

    static final int EXPLANATION_MAX = 300;

    private StoryConflictParser() {
        throw new UnsupportedOperationException("Utility class - do not instantiate");
    }

    static StoryConflictResult parse(ObjectMapper mapper, @Nullable String reply) {
        String json = reply == null ? "" : reply.strip();
        int objectStart = json.indexOf('{');
        int arrayStart = json.indexOf('[');
        boolean bareArray = arrayStart >= 0 && (objectStart < 0 || arrayStart < objectStart);
        int start = bareArray ? arrayStart : objectStart;
        int end = bareArray ? json.lastIndexOf(']') : json.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw unparseable("no JSON in the reply", null);
        }
        try {
            JsonNode root = mapper.readTree(json.substring(start, end + 1));
            JsonNode items = root.isArray() ? root : root.path("items");
            if (!items.isArray()) {
                throw unparseable("the reply has no list of verdicts", null);
            }
            Map<Integer, StoryConflictResult.Verdict> byCandidate = new LinkedHashMap<>();
            for (JsonNode node : items) {
                if (!node.isObject()) {
                    throw unparseable("a verdict is not an object", null);
                }
                Integer candidate = candidate(node.path("candidate"));
                if (candidate == null || byCandidate.containsKey(candidate)) {
                    continue;
                }
                String explanation = text(node.path("explanation"));
                byCandidate.put(candidate, new StoryConflictResult.Verdict(candidate,
                        StoryRelation.parse(text(node.path("relation"))), explanation == null ? "" : cut(explanation)));
            }
            return new StoryConflictResult(new ArrayList<>(byCandidate.values()));
        } catch (JacksonException e) {
            throw unparseable("invalid JSON: " + e.getOriginalMessage(), e);
        }
    }

    private static @Nullable Integer candidate(@Nullable JsonNode node) {
        if (node == null || !node.isValueNode() || node.isNull()) {
            return null;
        }
        if (node.isNumber()) {
            return node.canConvertToInt() ? node.intValue() : null;
        }
        try {
            return Integer.valueOf(node.asString().strip().replaceAll("[\\[\\]]", ""));
        } catch (NumberFormatException e) {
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

    private static String cut(String explanation) {
        String line = explanation.replaceAll("\\s+", " ");
        return line.length() <= EXPLANATION_MAX ? line : line.substring(0, EXPLANATION_MAX - 1).stripTrailing() + "…";
    }

    private static UnparseableGenerationException unparseable(String reason, @Nullable Throwable cause) {
        return DiscoveryInfrastructureExceptions.generationOutputUnparseable("Invalid story comparison: " + reason, cause);
    }
}
