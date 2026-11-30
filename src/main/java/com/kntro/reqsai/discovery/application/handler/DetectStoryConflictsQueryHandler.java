package com.kntro.reqsai.discovery.application.handler;

import com.kntro.reqsai.discovery.application.port.GenerationContext;
import com.kntro.reqsai.discovery.application.port.StoryConflictPort;
import com.kntro.reqsai.discovery.application.port.StoryConflictRequest;
import com.kntro.reqsai.discovery.application.port.StoryConflictResult;
import com.kntro.reqsai.discovery.application.port.StoryDraft;
import com.kntro.reqsai.discovery.application.port.UnparseableGenerationException;
import com.kntro.reqsai.discovery.application.port.UserStoryRepository;
import com.kntro.reqsai.discovery.application.query.DetectStoryConflictsQuery;
import com.kntro.reqsai.discovery.application.service.RealtimeSuggestionService;
import com.kntro.reqsai.discovery.domain.exception.DiscoveryExceptions;
import com.kntro.reqsai.discovery.domain.model.StoryRelation;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Compares a story with the stories of its backlog most like it (F3) and returns, for each, whether it duplicates,
 * contradicts or complements it, with a sentence that says why. It only informs: it never blocks an approval or
 * resolves anything, and nothing is stored.
 * <p>
 * The candidates are found by meaning, with the stories' embeddings (the same index the duplicate detection uses),
 * and at most {@link #MAX_COMPARISONS} are sent to the model in one call, however large the backlog is, to bound
 * cost and time. A story that is not indexed, or has nothing like it, has no candidates: the answer is an empty
 * comparison and the model is not called (and no allowance is spent). Otherwise the behaviour is that of the other
 * explicit AI requests: with no model the answer is {@code REQUIREMENT_GENERATION_FAILED}, with the monthly allowance
 * spent it is {@code AI_QUOTA_EXCEEDED} (402) before any call is made, an unusable reply is asked for once more,
 * and the tokens are metered as {@link AiFeature#STORY_CONFLICTS}. The stories' text is untrusted data for the model;
 * what the model returns is mapped back to the candidates by position and a candidate it did not classify counts as
 * {@code SIN_RELACION}.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DetectStoryConflictsQueryHandler {

    /** Most stories compared in one request. */
    public static final int MAX_COMPARISONS = 5;
    /** How many times the model is asked when its reply is not usable. */
    static final int MAX_ATTEMPTS = 2;
    /** Loose recall floor for the similarity search (cosine): a contradiction is rarely far in meaning. */
    static final double MIN_SIMILARITY = 0.5;

    private final UserStoryRepository stories;
    private final StoryConflictPort conflicts;
    private final RealtimeSuggestionService contextService;
    private final AiQuotaGuard quota;

    @Transactional(readOnly = true)
    public StoryConflicts handle(DetectStoryConflictsQuery query) {
        UserStory story = stories.findByIdAndProjectId(query.storyId(), query.projectId())
                .orElseThrow(() -> DiscoveryExceptions.userStoryNotFound(query.storyId()));

        List<StoryConflictRequest.Candidate> candidates = candidatesOf(story);
        if (candidates.isEmpty()) {
            return new StoryConflicts(story.getId(), 0, List.of());
        }
        if (!conflicts.isAvailable()) {
            throw DiscoveryExceptions.requirementGenerationFailed("The AI story comparison is not available");
        }
        quota.assertAvailable();

        StoryConflictRequest request = new StoryConflictRequest(draftOf(story), candidates, contextOf(story));
        StoryConflictResult result = AiUsageScope.call(AiFeature.STORY_CONFLICTS, query.projectId(),
                () -> classify(request));

        Map<Integer, StoryConflictResult.Verdict> byPosition = result.verdicts().stream()
                .filter(v -> v.candidate() >= 1 && v.candidate() <= candidates.size())
                .collect(Collectors.toMap(StoryConflictResult.Verdict::candidate, Function.identity(), (a, b) -> a));
        Map<UUID, String> titles = titlesOf(story.getProjectId(), candidates);
        List<StoryConflicts.Item> items = new ArrayList<>();
        for (int i = 0; i < candidates.size(); i++) {
            StoryConflictRequest.Candidate candidate = candidates.get(i);
            StoryConflictResult.Verdict verdict = byPosition.get(i + 1);
            items.add(new StoryConflicts.Item(candidate.id(), titles.getOrDefault(candidate.id(), ""),
                    verdict == null ? StoryRelation.SIN_RELACION : verdict.relation(),
                    verdict == null ? "" : verdict.explanation(), candidate.similarity()));
        }
        log.info("Story {} of project {} compared with {} stories: {} conflict(s)", story.getId(),
                query.projectId(), items.size(), items.stream().filter(i -> i.relation().isConflict()).count());
        return new StoryConflicts(story.getId(), items.size(), items);
    }

    private StoryConflictResult classify(StoryConflictRequest request) {
        for (int attempt = 1; ; attempt++) {
            try {
                return conflicts.classify(request);
            } catch (UnparseableGenerationException e) {
                if (attempt >= MAX_ATTEMPTS) {
                    throw DiscoveryExceptions.requirementGenerationFailed("The comparison could not be read");
                }
                log.info("Story conflicts: unusable model reply (attempt {}/{}), asking again: {}",
                        attempt, MAX_ATTEMPTS, e.getMessage());
            }
        }
    }

    /** The up to {@link #MAX_COMPARISONS} stories of the project most like this one, nearest first; the story itself excluded. */
    private List<StoryConflictRequest.Candidate> candidatesOf(UserStory story) {
        float[] embedding = story.getEmbedding();
        if (embedding == null) {
            return List.of();
        }
        List<UserStoryRepository.SimilarStory> similar = stories.findSimilarCandidates(story.getProjectId(),
                embedding, MIN_SIMILARITY, MAX_COMPARISONS + 1).stream()
                .filter(c -> !c.storyId().equals(story.getId()))
                .limit(MAX_COMPARISONS)
                .toList();
        if (similar.isEmpty()) {
            return List.of();
        }
        Map<UUID, UserStory> byId = new HashMap<>();
        stories.findAllByProjectIdAndIdIn(story.getProjectId(),
                similar.stream().map(UserStoryRepository.SimilarStory::storyId).toList())
                .forEach(s -> byId.put(s.getId(), s));
        List<StoryConflictRequest.Candidate> candidates = new ArrayList<>();
        for (UserStoryRepository.SimilarStory candidate : similar) {
            UserStory found = byId.get(candidate.storyId());
            if (found != null) {
                candidates.add(new StoryConflictRequest.Candidate(found.getId(), draftOf(found),
                        candidate.similarity()));
            }
        }
        return candidates;
    }

    private static Map<UUID, String> titlesOf(UUID projectId, List<StoryConflictRequest.Candidate> candidates) {
        return candidates.stream().collect(Collectors.toMap(StoryConflictRequest.Candidate::id,
                c -> c.story().title(), (a, b) -> a));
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
