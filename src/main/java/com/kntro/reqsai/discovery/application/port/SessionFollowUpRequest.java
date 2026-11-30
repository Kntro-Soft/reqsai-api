package com.kntro.reqsai.discovery.application.port;

import java.util.List;

/**
 * What the model is given to write the follow-up of one meeting.
 *
 * @param language       BCP-47 tag of the session (for example {@code es-PE}): the language the follow-up is written in
 * @param transcript     the conversation, one line per speaker turn, possibly cut to the most recent part
 * @param stories        the titles of the stories the meeting produced, to tell what was agreed
 * @param pendingQuestions the clarifying questions the assistant raised that nobody answered yet
 */
public record SessionFollowUpRequest(
        String language,
        String transcript,
        List<StoryLine> stories,
        List<String> pendingQuestions
) {

    public SessionFollowUpRequest {
        stories = stories == null ? List.of() : List.copyOf(stories);
        pendingQuestions = pendingQuestions == null ? List.of() : List.copyOf(pendingQuestions);
    }

    /** A story the meeting produced: its title and where it stands in the review. */
    public record StoryLine(String title, String status) {
    }
}
