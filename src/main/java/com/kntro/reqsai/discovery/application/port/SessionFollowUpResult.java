package com.kntro.reqsai.discovery.application.port;

import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * What the model writes as the follow-up of a meeting.
 *
 * @param summary       a short paragraph of what the meeting covered
 * @param decisions     what was agreed, each with the verbatim fragment of the conversation it rests on
 * @param openQuestions what is still to be answered by the client, each with the fragment that raised it
 */
public record SessionFollowUpResult(String summary, List<Point> decisions, List<Point> openQuestions) {

    public SessionFollowUpResult {
        decisions = decisions == null ? List.of() : List.copyOf(decisions);
        openQuestions = openQuestions == null ? List.of() : List.copyOf(openQuestions);
    }

    /** A decision or a question, with the quote of the conversation that supports it ({@code null} when it gave none). */
    public record Point(String text, @Nullable String evidence) {
    }
}
