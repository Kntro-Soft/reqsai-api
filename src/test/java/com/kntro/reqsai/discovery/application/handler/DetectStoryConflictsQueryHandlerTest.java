package com.kntro.reqsai.discovery.application.handler;

import com.kntro.reqsai.billing.domain.exception.BillingError;
import com.kntro.reqsai.billing.domain.exception.BillingExceptions;
import com.kntro.reqsai.discovery.application.port.StoryConflictPort;
import com.kntro.reqsai.discovery.application.port.StoryConflictRequest;
import com.kntro.reqsai.discovery.application.port.StoryConflictResult;
import com.kntro.reqsai.discovery.application.port.StoryConflictResult.Verdict;
import com.kntro.reqsai.discovery.application.port.UnparseableGenerationException;
import com.kntro.reqsai.discovery.application.port.UserStoryRepository;
import com.kntro.reqsai.discovery.application.query.DetectStoryConflictsQuery;
import com.kntro.reqsai.discovery.application.service.RealtimeSuggestionService;
import com.kntro.reqsai.discovery.domain.exception.DiscoveryError;
import com.kntro.reqsai.discovery.domain.model.Priority;
import com.kntro.reqsai.discovery.domain.model.StoryRelation;
import com.kntro.reqsai.discovery.domain.model.UserStory;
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
import java.util.ArrayList;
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

@DisplayName("Application: Detect conflicts between stories")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DetectStoryConflictsQueryHandlerTest {

    private static final float[] VECTOR = new float[EmbeddingPort.DIMENSIONS];

    @Mock
    private UserStoryRepository stories;
    @Mock
    private StoryConflictPort conflicts;
    @Mock
    private RealtimeSuggestionService contextService;
    @Mock
    private AiQuotaGuard quota;

    private DetectStoryConflictsQueryHandler handler;

    @BeforeEach
    void setUp() {
        handler = new DetectStoryConflictsQueryHandler(stories, conflicts, contextService, quota);
        when(conflicts.isAvailable()).thenReturn(true);
        when(contextService.profileContextFor(any(), anyString())).thenReturn(Optional.empty());
    }

    private static UserStory story(UUID projectId, String title) {
        UserStory story = new UserStory(projectId, title, "comensal", "cancelar una reserva", "liberar la mesa",
                Priority.HIGH, 3);
        story.addAcceptanceCriterion("Plazo", "hay una reserva", "cancela", "se cancela");
        return story;
    }

    private UserStory indexed(String title) {
        UserStory story = story(UUID.randomUUID(), title);
        story.assignEmbedding(VECTOR);
        when(stories.findByIdAndProjectId(story.getId(), story.getProjectId())).thenReturn(Optional.of(story));
        return story;
    }

    /** Makes the search return these stories, nearest first (similarity 0.9, 0.85, ...), and the story itself first. */
    private List<UserStory> similarTo(UserStory story, int count) {
        List<UserStory> found = new ArrayList<>();
        List<UserStoryRepository.SimilarStory> hits = new ArrayList<>();
        hits.add(new UserStoryRepository.SimilarStory(story.getId(), 1.0));
        for (int i = 1; i <= count; i++) {
            UserStory other = story(story.getProjectId(), "Otra " + i);
            found.add(other);
            hits.add(new UserStoryRepository.SimilarStory(other.getId(), 0.95 - i * 0.05));
        }
        when(stories.findSimilarCandidates(eq(story.getProjectId()), eq(VECTOR), anyDouble(), anyInt())).thenReturn(hits);
        when(stories.findAllByProjectIdAndIdIn(eq(story.getProjectId()), any())).thenReturn(found);
        return found;
    }

    private static DetectStoryConflictsQuery query(UserStory story) {
        return new DetectStoryConflictsQuery(story.getProjectId(), story.getId());
    }

    @Test
    @DisplayName("Given two stories with incompatible rules, when the analyst reviews conflicts, then the other one is CONTRADICTORIA with the sentence that says what clashes")
    void should_report_a_contradiction() {
        UserStory story = indexed("Cancelar hasta 2 horas antes");
        List<UserStory> found = similarTo(story, 2);
        when(conflicts.classify(any())).thenReturn(new StoryConflictResult(List.of(
                new Verdict(1, StoryRelation.CONTRADICTORIA, "Esta dice 2 horas y la otra 24."),
                new Verdict(2, StoryRelation.COMPLEMENTARIA, "Mismo flujo."))));

        StoryConflicts result = handler.handle(query(story));

        assertThat(result.compared()).isEqualTo(2);
        assertThat(result.items()).hasSize(2);
        StoryConflicts.Item first = result.items().getFirst();
        assertThat(first.storyId()).isEqualTo(found.getFirst().getId());
        assertThat(first.title()).isEqualTo("Otra 1");
        assertThat(first.relation()).isEqualTo(StoryRelation.CONTRADICTORIA);
        assertThat(first.explanation()).isEqualTo("Esta dice 2 horas y la otra 24.");
        assertThat(first.similarity()).isEqualTo(0.9, org.assertj.core.data.Offset.offset(0.0001));
        assertThat(result.items().get(1).relation()).isEqualTo(StoryRelation.COMPLEMENTARIA);
        verify(quota).assertAvailable();
        verify(stories, never()).save(any());
    }

    @Test
    @DisplayName("Given a story with nothing like it, when the analyst reviews conflicts, then it answers none compared without calling the model or spending the allowance")
    void should_not_call_the_model_without_candidates() {
        UserStory story = indexed("Cancelar");
        when(stories.findSimilarCandidates(any(), any(), anyDouble(), anyInt()))
                .thenReturn(List.of(new UserStoryRepository.SimilarStory(story.getId(), 1.0)));

        StoryConflicts result = handler.handle(query(story));

        assertThat(result.compared()).isZero();
        assertThat(result.items()).isEmpty();
        verify(conflicts, never()).classify(any());
        verifyNoInteractions(quota);
    }

    @Test
    @DisplayName("A story that is not indexed has nothing to compare with")
    void should_have_no_candidates_when_the_story_is_not_indexed() {
        UserStory story = story(UUID.randomUUID(), "Cancelar");
        when(stories.findByIdAndProjectId(story.getId(), story.getProjectId())).thenReturn(Optional.of(story));

        assertThat(handler.handle(query(story)).compared()).isZero();
        verify(stories, never()).findSimilarCandidates(any(), any(), anyDouble(), anyInt());
        verify(conflicts, never()).classify(any());
    }

    @Test
    @DisplayName("Given a huge backlog, when the analyst reviews conflicts, then only the 5 most similar are compared")
    void should_compare_at_most_five() {
        UserStory story = indexed("Cancelar");
        similarTo(story, 9);
        when(conflicts.classify(any())).thenReturn(new StoryConflictResult(List.of()));

        StoryConflicts result = handler.handle(query(story));

        assertThat(result.compared()).isEqualTo(DetectStoryConflictsQueryHandler.MAX_COMPARISONS).isEqualTo(5);
        ArgumentCaptor<StoryConflictRequest> request = ArgumentCaptor.forClass(StoryConflictRequest.class);
        verify(conflicts).classify(request.capture());
        assertThat(request.getValue().candidates()).hasSize(5);
        assertThat(request.getValue().candidates()).extracting(c -> c.story().title())
                .containsExactly("Otra 1", "Otra 2", "Otra 3", "Otra 4", "Otra 5");
    }

    @Test
    @DisplayName("A candidate the model did not classify, or a verdict for a candidate that does not exist, count as unrelated and as nothing")
    void should_default_to_unrelated_and_ignore_unknown_candidates() {
        UserStory story = indexed("Cancelar");
        similarTo(story, 2);
        when(conflicts.classify(any())).thenReturn(new StoryConflictResult(List.of(
                new Verdict(2, StoryRelation.DUPLICADA, "Es lo mismo."),
                new Verdict(7, StoryRelation.CONTRADICTORIA, "No existe."))));

        StoryConflicts result = handler.handle(query(story));

        assertThat(result.items()).extracting(StoryConflicts.Item::relation)
                .containsExactly(StoryRelation.SIN_RELACION, StoryRelation.DUPLICADA);
        assertThat(result.items().getFirst().explanation()).isEmpty();
    }

    @Test
    @DisplayName("An unusable reply is asked for once more; twice answers REQUIREMENT_GENERATION_FAILED")
    void should_ask_again_and_then_fail() {
        UserStory story = indexed("Cancelar");
        similarTo(story, 1);
        when(conflicts.classify(any()))
                .thenThrow(new UnparseableGenerationException("no JSON", null))
                .thenReturn(new StoryConflictResult(List.of(new Verdict(1, StoryRelation.DUPLICADA, "Igual."))));

        assertThat(handler.handle(query(story)).items().getFirst().relation()).isEqualTo(StoryRelation.DUPLICADA);
        verify(conflicts, times(2)).classify(any());

        when(conflicts.classify(any())).thenThrow(new UnparseableGenerationException("no JSON", null));
        assertThatThrownBy(() -> handler.handle(query(story)))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.error()).isEqualTo(DiscoveryError.REQUIREMENT_GENERATION_FAILED));
    }

    @Test
    @DisplayName("With the monthly allowance spent it fails with the guard's own error before calling the model")
    void should_check_the_quota_before_calling_the_model() {
        UserStory story = indexed("Cancelar");
        similarTo(story, 1);
        DomainException exceeded = BillingExceptions.aiQuotaExceeded("FREE", 100_000, 100_000, Instant.now());
        doThrow(exceeded).when(quota).assertAvailable();

        assertThatThrownBy(() -> handler.handle(query(story)))
                .isSameAs(exceeded)
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.error()).isEqualTo(BillingError.AI_QUOTA_EXCEEDED));
        verify(conflicts, never()).classify(any());
    }

    @Test
    @DisplayName("With no AI available it answers REQUIREMENT_GENERATION_FAILED without checking the quota")
    void should_fail_when_the_ai_is_not_available() {
        UserStory story = indexed("Cancelar");
        similarTo(story, 1);
        when(conflicts.isAvailable()).thenReturn(false);

        assertThatThrownBy(() -> handler.handle(query(story)))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.error()).isEqualTo(DiscoveryError.REQUIREMENT_GENERATION_FAILED));
        verifyNoInteractions(quota);
    }

    @Test
    @DisplayName("A story that is not in the project is not found")
    void should_not_find_an_unknown_story() {
        UUID projectId = UUID.randomUUID();
        UUID storyId = UUID.randomUUID();
        when(stories.findByIdAndProjectId(storyId, projectId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> handler.handle(new DetectStoryConflictsQuery(projectId, storyId)))
                .isInstanceOf(EntityNotFoundException.class);
    }
}
