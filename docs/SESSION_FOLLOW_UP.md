# Follow-up of a meeting (F5)

Closes the loop with the client: a summary of what was agreed and the questions still open, ready for the analyst to review, edit and send. **The system sends nothing and stores nothing** (sending messages to the client is a product and privacy decision that is left out).

`POST /api/projects/{projectId}/sessions/{sessionId}/follow-up` (no body, header `Api-Version: 1`, project permission `SESSION_READ`).

```json
{
  "summary": "Hablamos de cómo el comensal reserva una mesa en línea.",
  "decisions": [{ "text": "El comensal podrá reservar una mesa desde la web.", "evidence": "necesito que el comensal pueda reservar una mesa en línea" }],
  "openQuestions": [{ "text": "¿Con cuántas horas de anticipación se puede cancelar una reserva?", "evidence": null }],
  "language": "es-PE"
}
```

## What the model gets and what it may write

- The conversation: the speaker turns (`[Ana (Cliente)]: ...`) of the final segments when the speakers are known, else the stored transcript. A longer conversation than 60 000 characters keeps its last part, from the start of a line.
- The titles and status of the stories the meeting produced (up to 60), to word the decisions, and the clarifying questions the assistant raised that nobody answered (pending `CLARIFYING_QUESTION` suggestions). `questionsAsked` in the sessions list counts those suggestions.
- It writes **in the language of the session** (`language`, as created). It must rest every decision and question on the transcript, never invent an agreement, number, date or name, and put in `openQuestions` what the meeting left unsettled.
- `evidence` is a verbatim fragment of the conversation that supports the point. The API checks it against the transcript (ignoring case, accents and punctuation): one that is not really there, or shorter than 8 characters, is returned as `null`, so the screen never shows invented evidence. The point itself is kept for the analyst to judge.

## Privacy

The conversation is the client's. The transcript, the summary, the titles and the evidence **are never written to a log**, at any level: the use case and the adapter only log counts (characters, how many stories or points), and the parser's errors say which part of the contract was missing, never the model's text. The trace log of the prompt that the other AI adapters have is not in this one. The text reaches the model between tags, as untrusted data, and a look-alike of those tags is neutralized.

## Cost and errors

- A session without a transcript answers `422 SESSION_WITHOUT_CONTENT` before anything else: no allowance is checked or spent.
- It consumes the AI allowance, checked **before** the model is called (`402 AI_QUOTA_EXCEEDED`), and is metered as `AiFeature.SESSION_FOLLOW_UP`.
- With no model, or after an unusable reply asked for twice, `422 REQUIREMENT_GENERATION_FAILED`. A session outside the project, `404 SESSION_NOT_FOUND`. No migration.

## Design

`GenerateSessionFollowUpQueryHandler` orchestrates; `SessionFollowUpPort` is the output port (same pattern as `StoryImprovementPort`) and `LlmSessionFollowUpAdapter` follows `reqsai.ai.generation.provider`.
