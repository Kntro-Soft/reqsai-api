package com.kntro.reqsai.discovery.application.handler;

import com.kntro.reqsai.discovery.application.port.GenerationContext;
import com.kntro.reqsai.discovery.application.port.StoryDraft;
import com.kntro.reqsai.discovery.application.port.StoryEstimationPort;
import com.kntro.reqsai.discovery.application.port.StoryEstimationRequest;
import com.kntro.reqsai.discovery.application.port.StoryEstimationResult;
import com.kntro.reqsai.discovery.application.port.StoryEstimationResult.Confidence;
import com.kntro.reqsai.discovery.application.port.UnparseableGenerationException;
import com.kntro.reqsai.discovery.application.port.UserStoryRepository;
import com.kntro.reqsai.discovery.application.query.EstimateStoryQuery;
import com.kntro.reqsai.discovery.application.service.RealtimeSuggestionService;
import com.kntro.reqsai.discovery.domain.exception.DiscoveryExceptions;
import com.kntro.reqsai.discovery.domain.model.EstimationScale;
import com.kntro.reqsai.discovery.domain.model.UserStory;
import com.kntro.reqsai.shared.application.ai.AiFeature;
import com.kntro.reqsai.shared.application.ai.AiQuotaGuard;
import com.kntro.reqsai.shared.application.ai.AiUsageScope;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Asks the AI to suggest the points of a story (F2) and returns the suggestion, without changing anything: the team
 * decides, as in Planning Poker, and applying a value is the analyst's own edit of the story.
 * <p>
 * The model gets the story, the project's profile and up to {@link #MAX_REFERENCES} similar stories of the project
 * that already have points (found with the stories' embeddings, so they follow the meaning, not the words), to
 * calibrate what a point means for this team. With none, the estimate is still made but its confidence is
 * {@code LOW}. The value must belong to the team's scale ({@link EstimationScale}); when it does not, or the reply
 * is not the JSON contract, the model is asked once more and then the answer is
 * {@code REQUIREMENT_GENERATION_FAILED} (422). A suggestion from {@link EstimationScale#SPLIT_FROM} points up flags
 * {@code splitRecommended}.
 * <p>
 * Behaves like the other explicit AI requests: with no model the answer is {@code REQUIREMENT_GENERATION_FAILED},
 * with the monthly allowance spent it is {@code AI_QUOTA_EXCEEDED} (402) before any call is made, and the tokens
 * are metered as {@link AiFeature#STORY_ESTIMATION}. The story text is untrusted data for the model.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class EstimateStoryQueryHandler {

    /** How many times the model is asked when its reply is not usable. */
    static final int MAX_ATTEMPTS = 2;
    /** Similar estimated stories given to the model. */
    static final int MAX_REFERENCES = 3;
    /** Loose recall floor for the similarity search (cosine); stories below it are not similar enough to calibrate on. */
    static final double MIN_SIMILARITY = 0.5;
    /** Candidates read before keeping the estimated ones, since the story itself and unestimated ones are dropped. */
    private static final int CANDIDATES = 12;

    private final UserStoryRepository stories;
    private final StoryEstimationPort estimation;
    private final RealtimeSuggestionService contextService;
    private final AiQuotaGuard quota;

    @Transactional(readOnly = true)
    public StoryEstimate handle(EstimateStoryQuery query) {
        UserStory story = stories.findByIdAndProjectId(query.storyId(), query.projectId())
                .orElseThrow(() -> DiscoveryExceptions.userStoryNotFound(query.storyId()));
        if (!estimation.isAvailable()) {
            throw DiscoveryExceptions.requirementGenerationFailed("The AI story estimation is not available");
        }
        quota.assertAvailable();

        List<StoryEstimationRequest.Reference> references = referencesOf(story);
        StoryEstimationRequest request = new StoryEstimationRequest(draftOf(story), references, contextOf(story));
        StoryEstimationResult result = AiUsageScope.call(AiFeature.STORY_ESTIMATION, query.projectId(),
                () -> estimate(request));

        Confidence confidence = references.isEmpty() ? Confidence.LOW
                : result.confidence() == null ? Confidence.MEDIUM : result.confidence();
        log.info("Story {} of project {} estimated at {} points with {} reference(s), confidence {}",
                story.getId(), query.projectId(), result.suggestedPoints(), references.size(), confidence);
        return new StoryEstimate(story.getId(), result.suggestedPoints(), result.reason(), confidence,
                references.stream().map(r -> new StoryEstimate.Reference(r.id(), r.title(), r.points(), r.similarity()))
                        .toList(),
                EstimationScale.recommendsSplit(result.suggestedPoints()));
    }

    private StoryEstimationResult estimate(StoryEstimationRequest request) {
        for (int attempt = 1; ; attempt++) {
            try {
                StoryEstimationResult result = estimation.estimate(request);
                if (EstimationScale.contains(result.suggestedPoints())) {
                    return result;
                }
                if (attempt >= MAX_ATTEMPTS) {
                    throw DiscoveryExceptions.requirementGenerationFailed(
                            "The AI suggested a value outside the team's scale");
                }
                log.info("Story estimation: the model answered a value outside the scale (attempt {}/{}), asking again",
                        attempt, MAX_ATTEMPTS);
            } catch (UnparseableGenerationException e) {
                if (attempt >= MAX_ATTEMPTS) {
                    throw DiscoveryExceptions.requirementGenerationFailed("The estimate could not be read");
                }
                log.info("Story estimation: unusable model reply (attempt {}/{}), asking again: {}",
                        attempt, MAX_ATTEMPTS, e.getMessage());
            }
        }
    }

    /** The similar stories of the project that already have points, nearest first; none when the story is not indexed. */
    private List<StoryEstimationRequest.Reference> referencesOf(UserStory story) {
        float[] embedding = story.getEmbedding();
        if (embedding == null) {
            return List.of();
        }
        List<UserStoryRepository.SimilarStory> candidates = stories.findSimilarCandidates(story.getProjectId(),
                embedding, MIN_SIMILARITY, CANDIDATES).stream()
                .filter(c -> !c.storyId().equals(story.getId()))
                .toList();
        if (candidates.isEmpty()) {
            return List.of();
        }
        Map<UUID, UserStory> byId = stories.findAllByProjectIdAndIdIn(story.getProjectId(),
                        candidates.stream().map(UserStoryRepository.SimilarStory::storyId).toList()).stream()
                .collect(Collectors.toMap(UserStory::getId, Function.identity()));
        List<StoryEstimationRequest.Reference> references = new ArrayList<>();
        for (UserStoryRepository.SimilarStory candidate : candidates) {
            UserStory similar = byId.get(candidate.storyId());
            Integer points = similar == null ? null : similar.getStoryPoints();
            if (points != null && points > 0 && references.size() < MAX_REFERENCES) {
                references.add(new StoryEstimationRequest.Reference(similar.getId(), similar.getTitle(),
                        similar.getRole(), similar.getAction(), points, candidate.similarity()));
            }
        }
        return references;
    }

    private static StoryDraft draftOf(UserStory story) {
        return new StoryDraft(story.getTitle(), story.getRole(), story.getAction(), story.getBenefit(),
                story.getAcceptanceCriteria().stream()
                        .map(c -> new StoryDraft.CriterionDraft(c.getScenario(), c.getGiven(), c.getWhen(), c.getThen()))
                        .toList());
    }

    private @Nullable GenerationContext contextOf(UserStory story) {
        return contextService.profileContextFor(story.getProjectId(), story.toCanonicalText()).orElse(null);
    }
}
