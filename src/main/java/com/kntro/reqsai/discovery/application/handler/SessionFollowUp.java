package com.kntro.reqsai.discovery.application.handler;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * The follow-up of a meeting the AI wrote (F5), for the analyst to review, edit and send to the client by hand.
 * Nothing here is stored or sent.
 *
 * @param language the session's BCP-47 tag, the language it is written in
 */
public record SessionFollowUp(UUID sessionId, String summary, List<Point> decisions, List<Point> openQuestions,
                              String language) {

    public SessionFollowUp {
        decisions = List.copyOf(decisions);
        openQuestions = List.copyOf(openQuestions);
    }

    /** A decision or an open question, with the fragment of the transcript it rests on when the model gave a real one. */
    public record Point(String text, @Nullable String evidence) {
    }
}
