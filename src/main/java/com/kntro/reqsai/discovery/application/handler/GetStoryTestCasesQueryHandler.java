package com.kntro.reqsai.discovery.application.handler;

import com.kntro.reqsai.discovery.application.port.UserStoryRepository;
import com.kntro.reqsai.discovery.application.query.GetStoryTestCasesQuery;
import com.kntro.reqsai.discovery.application.service.TestCaseDeriver;
import com.kntro.reqsai.discovery.domain.exception.DiscoveryExceptions;
import com.kntro.reqsai.discovery.domain.model.UserStory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The test cases of a story (F6): one per acceptance criterion, derived on the spot by
 * {@link TestCaseDeriver}; nothing is stored and no AI is used. A story without criteria answers
 * {@code 422 STORY_WITHOUT_CRITERIA}, since there is nothing to derive from.
 */
@Component
@RequiredArgsConstructor
public class GetStoryTestCasesQueryHandler {

    private final UserStoryRepository stories;

    @Transactional(readOnly = true)
    public StoryTestCases handle(GetStoryTestCasesQuery query) {
        UserStory story = stories.findByIdAndProjectId(query.storyId(), query.projectId())
                .orElseThrow(() -> DiscoveryExceptions.userStoryNotFound(query.storyId()));
        if (story.getAcceptanceCriteria().isEmpty()) {
            throw DiscoveryExceptions.storyWithoutCriteria(story.getId());
        }
        return new StoryTestCases(story.getId(), story.getTitle(), TestCaseDeriver.derive(story));
    }
}
