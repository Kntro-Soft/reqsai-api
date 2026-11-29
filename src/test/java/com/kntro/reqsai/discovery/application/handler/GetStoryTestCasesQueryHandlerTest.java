package com.kntro.reqsai.discovery.application.handler;

import com.kntro.reqsai.discovery.application.port.UserStoryRepository;
import com.kntro.reqsai.discovery.application.query.GetStoryTestCasesQuery;
import com.kntro.reqsai.discovery.domain.exception.DiscoveryError;
import com.kntro.reqsai.discovery.domain.model.Priority;
import com.kntro.reqsai.discovery.domain.model.UserStory;
import com.kntro.reqsai.shared.domain.exception.DomainException;
import com.kntro.reqsai.shared.domain.exception.EntityNotFoundException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@DisplayName("Application: Get the test cases of a story")
@ExtendWith(MockitoExtension.class)
class GetStoryTestCasesQueryHandlerTest {

    @Mock
    private UserStoryRepository stories;
    @InjectMocks
    private GetStoryTestCasesQueryHandler handler;

    private static UserStory story() {
        return new UserStory(UUID.randomUUID(), "Reservar una mesa", "comensal", "reservar", "comer",
                Priority.HIGH, 3);
    }

    @Test
    @DisplayName("Given a story with criteria, when the team asks for its test cases, then it gets one per criterion")
    void should_return_one_case_per_criterion() {
        UserStory story = story();
        story.addAcceptanceCriterion("Camino feliz", "hay mesas", "reserva", "confirma");
        story.addAcceptanceCriterion("Sin mesas", "no hay mesas", "reserva", "avisa");
        when(stories.findByIdAndProjectId(story.getId(), story.getProjectId())).thenReturn(Optional.of(story));

        StoryTestCases result = handler.handle(new GetStoryTestCasesQuery(story.getProjectId(), story.getId()));

        assertThat(result.cases()).hasSize(2);
        assertThat(result.storyTitle()).isEqualTo("Reservar una mesa");
    }

    @Test
    @DisplayName("Given a story without criteria, when the team asks for test cases, then it answers STORY_WITHOUT_CRITERIA")
    void should_refuse_a_story_without_criteria() {
        UserStory story = story();
        when(stories.findByIdAndProjectId(story.getId(), story.getProjectId())).thenReturn(Optional.of(story));

        assertThatThrownBy(() -> handler.handle(new GetStoryTestCasesQuery(story.getProjectId(), story.getId())))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.error()).isEqualTo(DiscoveryError.STORY_WITHOUT_CRITERIA));
    }

    @Test
    @DisplayName("A story that is not in the project is not found")
    void should_not_find_an_unknown_story() {
        UUID projectId = UUID.randomUUID();
        UUID storyId = UUID.randomUUID();
        when(stories.findByIdAndProjectId(storyId, projectId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> handler.handle(new GetStoryTestCasesQuery(projectId, storyId)))
                .isInstanceOf(EntityNotFoundException.class);
    }
}
