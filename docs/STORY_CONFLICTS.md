# Duplicates and contradictions between stories (F3)

Avoids rework and requirements that step on each other ("cancel up to 2 hours before" against "cancel up to 24 hours before"). For a story, the AI compares it with the stories of the backlog most like it and says, for each, whether it **duplicates** it, **contradicts** it, **complements** it or has no relation, with a sentence that says why. It only informs: it never blocks an approval and the analyst decides.

`POST /api/projects/{projectId}/stories/{storyId}/conflicts` (no body, header `Api-Version: 1`, project permission `STORY_READ`).

```json
{
  "storyId": "…",
  "compared": 1,
  "items": [{
    "storyId": "…", "title": "Cancelar una reserva hasta 24 horas antes",
    "relation": "CONTRADICTORIA",
    "explanation": "Esta permite cancelar hasta 24 horas antes y la otra hasta 2 horas antes.",
    "similarity": 0.88
  }]
}
```

## Rules

- **Candidates**: the stories of the project nearest in meaning to the story (the embeddings the duplicate detection already uses, `findSimilarCandidates`, cosine of at least 0.5), the story itself excluded. However large the backlog is, **at most 5** are compared (`DetectStoryConflictsQueryHandler.MAX_COMPARISONS`) and they go to the model in one call.
- **Relations** (`StoryRelation`): `DUPLICADA`, `CONTRADICTORIA`, `COMPLEMENTARIA`, `SIN_RELACION`. The prompt asks to be conservative with `CONTRADICTORIA` (a false alarm costs the analyst's time). An unknown relation from the model counts as `SIN_RELACION`, and so does a candidate the model did not classify.
- **No candidates** (nothing like the story, or the story is not indexed): `compared` is 0, `items` is empty, the model is **not called** and the allowance is not spent. The screen says no conflicts were found.
- **Nothing is stored**: the result is computed on each request (a stored cache with a timestamp would need a table, and was left out).
- **Untrusted text**: the stories (and the criteria) go to the model between tags, as data; a look-alike of those tags in the text is neutralized.

## Cost and errors

It consumes the AI allowance and is metered as `AiFeature.STORY_CONFLICTS`, checked **before** the model is called (`402 AI_QUOTA_EXCEEDED`). With no model available the answer is `422 REQUIREMENT_GENERATION_FAILED`; an unusable reply is asked for once more and then answers the same. A story outside the project is `404 USER_STORY_NOT_FOUND`. No migration.

## Design

`DetectStoryConflictsQueryHandler` orchestrates; `StoryConflictPort` is the output port (same pattern as `StoryImprovementPort`) and `LlmStoryConflictAdapter` follows `reqsai.ai.generation.provider`.
