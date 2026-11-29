package com.kntro.reqsai.discovery.application.port;

import com.kntro.reqsai.discovery.domain.model.StoryRelation;

import java.util.List;

/**
 * What the model says about each compared story.
 *
 * @param verdicts one per candidate the model classified, by the candidate's position (from 1) in the request
 */
public record StoryConflictResult(List<Verdict> verdicts) {

    public StoryConflictResult {
        verdicts = verdicts == null ? List.of() : List.copyOf(verdicts);
    }

    /** The relation of one candidate to the story, with a sentence that says why. */
    public record Verdict(int candidate, StoryRelation relation, String explanation) {
    }
}
