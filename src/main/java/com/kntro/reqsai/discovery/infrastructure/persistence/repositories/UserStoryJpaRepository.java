package com.kntro.reqsai.discovery.infrastructure.persistence.repositories;

import com.kntro.reqsai.discovery.domain.model.StorySourceFragment;
import com.kntro.reqsai.discovery.domain.model.UserStory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Spring Data repository for {@link UserStory} (tenant-scoped table {@code user_stories}).
 * Extends {@link JpaSpecificationExecutor} so the backlog listing can compose optional server-side
 * filters via the Criteria API — predicates are added only for non-null filters, which sidesteps the
 * untyped-null-parameter problem of guarded HQL and keeps filtering + paging in the database.
 */
public interface UserStoryJpaRepository extends JpaRepository<UserStory, UUID>, JpaSpecificationExecutor<UserStory> {

    Page<UserStory> findAllByProjectId(UUID projectId, Pageable pageable);

    Page<UserStory> findAllBySessionId(UUID sessionId, Pageable pageable);

    Optional<UserStory> findByIdAndProjectId(UUID id, UUID projectId);

    /** Stories of the project whose id is in the given collection (ids in other projects are excluded). */
    List<UserStory> findAllByProjectIdAndIdIn(UUID projectId, List<UUID> ids);

    /** Stories persisted without an embedding (provider down/failed at write time), oldest first. */
    List<UserStory> findAllByProjectIdAndEmbeddingIsNull(UUID projectId, Pageable pageable);

    void deleteAllBySessionId(UUID sessionId);

    /** The source fragments, of any story, that point at the session. */
    @Query("select f from UserStory s join s.sourceFragments f where f.sessionId = :sessionId")
    List<StorySourceFragment> findSourceFragmentsBySessionId(@Param("sessionId") UUID sessionId);

    /**
     * Smallest pgvector cosine <em>distance</em> ({@code <=>}, in {@code [0,2]}) between the given
     * vector literal and any embedded story of the project. Native because pgvector operators are not
     * HQL; runs on the tenant connection so {@code search_path} already targets the right schema.
     */
    @SuppressWarnings("SqlResolve")
    @Query(value = """
            select min(embedding <=> cast(:embedding as vector))
            from user_stories
            where project_id = :projectId and embedding is not null
            """, nativeQuery = true)
    Optional<Double> minCosineDistance(@Param("projectId") UUID projectId, @Param("embedding") String embedding);

    /**
     * Cosine <em>distance</em> between the given vector literal and one embedded story of the project;
     * empty when the story is not in the project or has no embedding yet.
     */
    @SuppressWarnings("SqlResolve")
    @Query(value = """
            select embedding <=> cast(:embedding as vector)
            from user_stories
            where id = :storyId and project_id = :projectId and embedding is not null
            """, nativeQuery = true)
    Optional<Double> cosineDistanceTo(@Param("projectId") UUID projectId, @Param("storyId") UUID storyId,
                                      @Param("embedding") String embedding);

    /**
     * Returns the {@code (id, distance)} pair for the story that is closest (smallest cosine
     * distance) to the given vector within the project, or empty when no embedded stories exist.
     * Uses a {@code LIMIT 1} scan so the database only materialises one row.
     */
    @SuppressWarnings("SqlResolve")
    @Query(value = """
            select id, (embedding <=> cast(:embedding as vector)) as dist
            from user_stories
            where project_id = :projectId and embedding is not null
            order by dist
            limit 1
            """, nativeQuery = true)
    List<Object[]> findClosest(@Param("projectId") UUID projectId, @Param("embedding") String embedding);

    /**
     * The {@code limit} stories closest (smallest cosine distance) to the given vector within the
     * project, ordered nearest-first. Feeds the realtime generation context with the slice of the
     * backlog most relevant to the recent transcript.
     */
    @SuppressWarnings("SqlResolve")
    @Query(value = """
            select * from user_stories
            where project_id = :projectId and embedding is not null
            order by embedding <=> cast(:embedding as vector)
            limit :limit
            """, nativeQuery = true)
    List<UserStory> findTopSimilar(@Param("projectId") UUID projectId,
                                   @Param("embedding") String embedding,
                                   @Param("limit") int limit);

    /**
     * The {@code (id, distance)} pairs for up to {@code limit} stories whose cosine <em>distance</em>
     * to the given vector is within {@code maxDistance} (i.e. cosine similarity {@code >= 1 - maxDistance}),
     * nearest first. Used to surface loose-recall paraphrase candidates for the LLM dedup/UPDATE judge:
     * the recall threshold is deliberately loose (well below the auto-dedup bar) so synonym paraphrases
     * that sit at cosine 0.55–0.82 are still offered as candidate matches the model can converge onto.
     */
    @SuppressWarnings("SqlResolve")
    @Query(value = """
            select id, (embedding <=> cast(:embedding as vector)) as dist
            from user_stories
            where project_id = :projectId and embedding is not null
              and (embedding <=> cast(:embedding as vector)) <= :maxDistance
            order by dist
            limit :limit
            """, nativeQuery = true)
    List<Object[]> findSimilarWithin(@Param("projectId") UUID projectId,
                                     @Param("embedding") String embedding,
                                     @Param("maxDistance") double maxDistance,
                                     @Param("limit") int limit);
}
