package com.kntro.reqsai.discovery.application.handler;

import com.kntro.reqsai.discovery.domain.model.StoryRelation;

import java.util.List;
import java.util.UUID;

/**
 * How the stories most like a story relate to it (F3). Nothing here is stored.
 *
 * @param storyId  the story under review
 * @param compared how many stories were compared (at most {@link DetectStoryConflictsQueryHandler#MAX_COMPARISONS});
 *                 0 when the story has none like it, in which case the model was not called
 * @param items    one per compared story, nearest first, each with the relation the AI found and why
 */
public record StoryConflicts(UUID storyId, int compared, List<Item> items) {

    public StoryConflicts {
        items = List.copyOf(items);
    }

    /** A compared story. */
    public record Item(UUID storyId, String title, StoryRelation relation, String explanation, double similarity) {
    }
}
