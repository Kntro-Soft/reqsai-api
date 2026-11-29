# Story point estimation with AI (F2)

Saves time in the planning and gives the team a starting point to vote on, as in Planning Poker: the AI suggests the points of a story with a reason and the similar stories already estimated that it was calibrated against. It only **suggests**: the story does not change until the analyst edits `storyPoints` (the usual story edit).

`POST /api/projects/{projectId}/stories/{storyId}/estimate` (no body, header `Api-Version: 1`, project permission `STORY_WRITE`).

```json
{
  "storyId": "…",
  "suggestedPoints": 5,
  "reason": "Es parecida a «Reservar una mesa» (5), pero suma el pago con tarjeta.",
  "confidence": "MEDIUM",
  "similarStories": [{ "id": "…", "title": "Reservar una mesa en línea", "points": 5, "similarity": 0.82 }],
  "splitRecommended": false
}
```

## Rules

- **Scale**: `1, 2, 3, 5, 8, 13, 21` (`EstimationScale`). A value outside it is never returned: the model is asked once more and then the answer is `422 REQUIREMENT_GENERATION_FAILED` (the same happens with a reply that is not the JSON contract).
- **References**: up to 3 stories of the project that already have points (greater than 0), found with the stories' embeddings (cosine similarity of at least 0.5, `findSimilarCandidates`), nearest first, the story itself excluded. A story that is not indexed, or a project without estimated stories, has none.
- **Confidence**: `LOW`, `MEDIUM` or `HIGH`. With no references it is `LOW` whatever the model said (the warning of low confidence); when the model says none, `MEDIUM`.
- **Split**: from 13 points `splitRecommended` is `true`: the story is too big to build as one (it links with the atomicity of the quality score).
- **Untrusted text**: the story, the references and the project profile go to the model between tags, as data; a look-alike of those tags in the text is neutralized.

## Cost and errors

It consumes the AI allowance and is metered as `AiFeature.STORY_ESTIMATION`. The allowance is checked **before** the model is called (`402 AI_QUOTA_EXCEEDED`); with no model available the answer is `422 REQUIREMENT_GENERATION_FAILED`; a story outside the project, `404 USER_STORY_NOT_FOUND`. No migration (`ai_usage_events.feature` is a free `varchar(32)`).

## Design

`EstimateStoryQueryHandler` orchestrates; `StoryEstimationPort` is the output port (same pattern as `StoryImprovementPort`) and `LlmStoryEstimationAdapter` follows `reqsai.ai.generation.provider` (OpenAI in JSON mode, or the generic chat model: Gemini in production).
