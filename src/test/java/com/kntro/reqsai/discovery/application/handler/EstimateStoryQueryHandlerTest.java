package com.kntro.reqsai.discovery.application.handler;

import com.kntro.reqsai.discovery.application.port.StoryEstimationPort;
import com.kntro.reqsai.discovery.application.port.StoryEstimationRequest;
import com.kntro.reqsai.discovery.application.port.StoryEstimationResult;
import com.kntro.reqsai.discovery.application.port.StoryEstimationResult.Confidence;
import com.kntro.reqsai.discovery.application.port.UnparseableGenerationException;
import com.kntro.reqsai.discovery.application.port.UserStoryRepository;
import com.kntro.reqsai.discovery.application.query.EstimateStoryQuery;
import com.kntro.reqsai.discovery.application.service.RealtimeSuggestionService;
import com.kntro.reqsai.discovery.domain.exception.DiscoveryError;
import com.kntro.reqsai.discovery.domain.model.Priority;
import com.kntro.reqsai.discovery.domain.model.UserStory;
import com.kntro.reqsai.billing.domain.exception.BillingError;
import com.kntro.reqsai.billing.domain.exception.BillingExceptions;
import com.kntro.reqsai.shared.application.ai.AiQuotaGuard;
import com.kntro.reqsai.shared.application.port.EmbeddingPort;
import com.kntro.reqsai.shared.domain.exception.DomainException;
import com.kntro.reqsai.shared.domain.exception.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@DisplayName("Application: Estimate a story with AI")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EstimateStoryQueryHandlerTest {

    private static final float[] VECTOR = new float[EmbeddingPort.DIMENSIONS];

    @Mock
    private UserStoryRepository stories;
    @Mock
    private StoryEstimationPort estimation;
    @Mock
    private RealtimeSuggestionService contextService;
    @Mock
    private AiQuotaGuard quota;

    private EstimateStoryQueryHandler handler;

    @BeforeEach
    void setUp() {
        handler = new EstimateStoryQueryHandler(stories, estimation, contextService, quota);
        when(estimation.isAvailable()).thenReturn(true);
        when(contextService.profileContextFor(any(), anyString())).thenReturn(Optional.empty());
    }

    private static UserStory story(UUID projectId, String title, Integer points) {
        return new UserStory(projectId, title, "comensal", "reservar una mesa", "no llamar", Priority.HIGH, points);
    }

    private UserStory indexedStory() {
        UserStory story = story(UUID.randomUUID(), "Pagar la reserva", null);
        story.assignEmbedding(VECTOR);
        when(stories.findByIdAndProjectId(story.getId(), story.getProjectId())).thenReturn(Optional.of(story));
        return story;
    }

    private static EstimateStoryQuery query(UserStory story) {
        return new EstimateStoryQuery(story.getProjectId(), story.getId());
    }

    private static StoryEstimationResult answer(int points, Confidence confidence) {
        return new StoryEstimationResult(points, "porque sí", confidence);
    }

    @Test
    @DisplayName("Given similar estimated stories, when the analyst asks for an estimate, then it returns a value of the scale with the reason and the references, and calibrates against them")
    void should_estimate_with_references() {
        UserStory story = indexedStory();
        UserStory withPoints = story(story.getProjectId(), "Reservar en línea", 5);
        UserStory withoutPoints = story(story.getProjectId(), "Cancelar la reserva", null);
        UserStory zero = story(story.getProjectId(), "Ver el menú", 0);
        when(stories.findSimilarCandidates(eq(story.getProjectId()), eq(VECTOR), anyDouble(), anyInt())).thenReturn(List.of(
                new UserStoryRepository.SimilarStory(story.getId(), 1.0),
                new UserStoryRepository.SimilarStory(withoutPoints.getId(), 0.9),
                new UserStoryRepository.SimilarStory(zero.getId(), 0.85),
                new UserStoryRepository.SimilarStory(withPoints.getId(), 0.8)));
        when(stories.findAllByProjectIdAndIdIn(eq(story.getProjectId()), any()))
                .thenReturn(List.of(withPoints, withoutPoints, zero));
        when(estimation.estimate(any())).thenReturn(answer(5, Confidence.HIGH));

        StoryEstimate estimate = handler.handle(query(story));

        assertThat(estimate.suggestedPoints()).isEqualTo(5);
        assertThat(estimate.reason()).isEqualTo("porque sí");
        assertThat(estimate.confidence()).isEqualTo(Confidence.HIGH);
        assertThat(estimate.splitRecommended()).isFalse();
        assertThat(estimate.similarStories()).singleElement().satisfies(reference -> {
            assertThat(reference.id()).isEqualTo(withPoints.getId());
            assertThat(reference.points()).isEqualTo(5);
            assertThat(reference.similarity()).isEqualTo(0.8);
        });
        ArgumentCaptor<StoryEstimationRequest> request = ArgumentCaptor.forClass(StoryEstimationRequest.class);
        verify(estimation).estimate(request.capture());
        assertThat(request.getValue().references()).extracting(StoryEstimationRequest.Reference::title)
                .containsExactly("Reservar en línea");
        verify(stories, never()).save(any());
    }

    @Test
    @DisplayName("Given a project without estimated stories, when the analyst asks, then it still suggests a value but with LOW confidence whatever the model said")
    void should_force_low_confidence_without_references() {
        UserStory story = indexedStory();
        when(stories.findSimilarCandidates(any(), any(), anyDouble(), anyInt())).thenReturn(List.of());
        when(estimation.estimate(any())).thenReturn(answer(3, Confidence.HIGH));

        StoryEstimate estimate = handler.handle(query(story));

        assertThat(estimate.suggestedPoints()).isEqualTo(3);
        assertThat(estimate.confidence()).isEqualTo(Confidence.LOW);
        assertThat(estimate.similarStories()).isEmpty();
    }

    @Test
    @DisplayName("A story that is not indexed has no references and is estimated from the story alone")
    void should_estimate_a_story_without_embedding() {
        UserStory story = story(UUID.randomUUID(), "Pagar", null);
        when(stories.findByIdAndProjectId(story.getId(), story.getProjectId())).thenReturn(Optional.of(story));
        when(estimation.estimate(any())).thenReturn(answer(2, null));

        StoryEstimate estimate = handler.handle(query(story));

        assertThat(estimate.confidence()).isEqualTo(Confidence.LOW);
        verify(stories, never()).findSimilarCandidates(any(), any(), anyDouble(), anyInt());
    }

    @Test
    @DisplayName("A suggestion from 13 points recommends splitting the story; 8 does not")
    void should_recommend_splitting_from_13_points() {
        UserStory story = indexedStory();
        when(stories.findSimilarCandidates(any(), any(), anyDouble(), anyInt())).thenReturn(List.of());
        when(estimation.estimate(any())).thenReturn(answer(13, Confidence.MEDIUM), answer(21, null), answer(8, null));

        assertThat(handler.handle(query(story)).splitRecommended()).isTrue();
        assertThat(handler.handle(query(story)).splitRecommended()).isTrue();
        assertThat(handler.handle(query(story)).splitRecommended()).isFalse();
    }

    @Test
    @DisplayName("A value outside the scale is asked for once more; if it is valid the second time, that is the answer")
    void should_ask_again_for_a_value_outside_the_scale() {
        UserStory story = indexedStory();
        when(stories.findSimilarCandidates(any(), any(), anyDouble(), anyInt())).thenReturn(List.of());
        when(estimation.estimate(any())).thenReturn(answer(4, Confidence.MEDIUM), answer(5, Confidence.MEDIUM));

        StoryEstimate estimate = handler.handle(query(story));

        assertThat(estimate.suggestedPoints()).isEqualTo(5);
        verify(estimation, times(2)).estimate(any());
    }

    @Test
    @DisplayName("A value outside the scale twice answers REQUIREMENT_GENERATION_FAILED")
    void should_fail_after_two_values_outside_the_scale() {
        UserStory story = indexedStory();
        when(stories.findSimilarCandidates(any(), any(), anyDouble(), anyInt())).thenReturn(List.of());
        when(estimation.estimate(any())).thenReturn(answer(4, null), answer(100, null));

        assertThatThrownBy(() -> handler.handle(query(story)))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.error()).isEqualTo(DiscoveryError.REQUIREMENT_GENERATION_FAILED));
        verify(estimation, times(2)).estimate(any());
    }

    @Test
    @DisplayName("An invalid JSON reply is asked for once more and then answers REQUIREMENT_GENERATION_FAILED")
    void should_fail_after_two_unparseable_replies() {
        UserStory story = indexedStory();
        when(stories.findSimilarCandidates(any(), any(), anyDouble(), anyInt())).thenReturn(List.of());
        when(estimation.estimate(any())).thenThrow(new UnparseableGenerationException("no JSON", null));

        assertThatThrownBy(() -> handler.handle(query(story)))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.error()).isEqualTo(DiscoveryError.REQUIREMENT_GENERATION_FAILED));
        verify(estimation, times(2)).estimate(any());
    }

    @Test
    @DisplayName("With the monthly allowance spent it fails with the guard's own error before calling the model")
    void should_check_the_quota_before_calling_the_model() {
        UserStory story = indexedStory();
        DomainException exceeded = BillingExceptions.aiQuotaExceeded("FREE", 100_000, 100_000, Instant.now());
        doThrow(exceeded).when(quota).assertAvailable();

        assertThatThrownBy(() -> handler.handle(query(story)))
                .isSameAs(exceeded)
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.error()).isEqualTo(BillingError.AI_QUOTA_EXCEEDED));
        verify(estimation, never()).estimate(any());
    }

    @Test
    @DisplayName("With no AI available it answers REQUIREMENT_GENERATION_FAILED without checking the quota")
    void should_fail_when_the_ai_is_not_available() {
        UserStory story = indexedStory();
        when(estimation.isAvailable()).thenReturn(false);

        assertThatThrownBy(() -> handler.handle(query(story)))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.error()).isEqualTo(DiscoveryError.REQUIREMENT_GENERATION_FAILED));
        verifyNoInteractions(quota);
        verify(estimation, never()).estimate(any());
    }

    @Test
    @DisplayName("A story that is not in the project is not found")
    void should_not_find_an_unknown_story() {
        UUID projectId = UUID.randomUUID();
        UUID storyId = UUID.randomUUID();
        when(stories.findByIdAndProjectId(storyId, projectId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> handler.handle(new EstimateStoryQuery(projectId, storyId)))
                .isInstanceOf(EntityNotFoundException.class);
        verifyNoInteractions(quota);
    }
}
