# Session coverage (F4)

Answers "did I miss anything the client said?": which parts of a finished meeting no story covers.

`GET /api/projects/{projectId}/sessions/{sessionId}/coverage` (header `Api-Version: 1`, project permission `SESSION_READ`). No AI, nothing stored, no migration.

- A session still `DRAFT`, `RECORDING`, `PAUSED` or `PROCESSING` answers `422 SESSION_NOT_FINISHED`; an unknown session, or one of another project, `404 SESSION_NOT_FOUND`.
- The response is `{ coveragePercent, relevantSegments, coveredSegments, uncovered: [{ sequence, startMs, endMs, speaker, text }] }`.

## The rule

`SessionCoverageCalculator` holds both rules as constants:

| Rule | Value |
|---|---|
| A segment is **covered** when the time ranges of the stories' source fragments overlap at least this share of its duration | `OVERLAP_THRESHOLD = 0.5` |
| A segment is **trivial** (not counted, neither covered nor missing) when it has fewer words than | `MIN_WORDS = 4` |
| ... or it has up to this many words and holds a greeting or farewell phrase ("hola", "buenos días", "gracias", "hasta luego", ...) | `GREETING_MAX_WORDS = 8` |
| ... or every word is filler ("ok", "claro", "mmm", "perfecto", ...) | `FILLER_WORDS` |
| ... or more than half of its words sit in sentences that end in a question mark (the interviewer asking, not the client stating a requirement) | `isMostlyQuestions` |

The range of a fragment goes from the segment where its quote starts to the one where it ends (`QuoteLocator.span` over the few segments after it, as in the story sources view). A fragment without a segment (older stories, or a quote the model gave that could not be located) covers nothing. `coveragePercent` is covered over relevant segments, rounded down, so 100 always means nothing is missing; it is 0 when the transcript has nothing relevant (check `relevantSegments`).

## Generate a story from a fragment

`POST /api/projects/{projectId}/sessions/{sessionId}/coverage/segments/{sequence}/story` (`SESSION_RUN`) runs the regular extraction over that one segment and returns the suggestions raised, pending in the session's review tray, each with the fragment as its origin (`evidence`). The list is empty when the backlog or a pending suggestion already covers it. It consumes the AI allowance (metered as `FINAL_STORIES`): `402 AI_QUOTA_EXCEEDED` is raised before the model is called, `422 REQUIREMENT_GENERATION_FAILED` when no model is available, `404 TRANSCRIPT_SEGMENT_NOT_FOUND` for an unknown segment. The segment text reaches the model as untrusted data, like any transcript.
