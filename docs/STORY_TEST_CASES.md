# Test cases from acceptance criteria (F6)

Gives the development team something to act on: from each Given / When / Then criterion of a story comes a test case ready to review. They are a **starting point** the team reviews, not a finished test plan.

No AI is used, nothing is stored and there is no migration: the cases are derived on the spot by `TestCaseDeriver`. All endpoints need the project permission `STORY_READ` (header `Api-Version: 1`).

## One story

`GET /api/projects/{projectId}/stories/{storyId}/test-cases` returns `{ storyId, storyTitle, items }`, one item per criterion in the order they were written:

| Field | Comes from |
|---|---|
| `title` | the criterion's scenario; with none, the story title and the criterion's number (`Reservar una mesa (#2)`), cut to 200 characters |
| `preconditions` | the Given, one item per line or semicolon |
| `steps` | the When, one item per line or semicolon |
| `expectedResult` | the Then |
| `number`, `criterionId` | position in the story (from 1) and the criterion |

A story without criteria answers `422 STORY_WITHOUT_CRITERIA` (add criteria first); an unknown story, `404 USER_STORY_NOT_FOUND`.

## The whole project

`GET /api/projects/{projectId}/test-cases?format=csv|md&status=APPROVED&language=es|en` downloads the cases of every story that has criteria, or only those in `status`. `format` defaults to `csv`, `language` (of the Markdown) to `es`.

- **CSV** (RFC 4180, UTF-8, CRLF): `story_id, story_title, story_status, test_case, title, preconditions, steps, expected_result`, one row per case. Several preconditions or steps go one per line inside the field. A cell that starts with `=`, `+`, `-`, `@` or a tab is prefixed with `'` so a spreadsheet never runs it as a formula.
- **Markdown**: a heading per story, a section per case with its preconditions, numbered steps and expected result.

Stories without criteria are left out; when none has criteria, `422 STORY_WITHOUT_CRITERIA` and no file. An unsupported `format` or `status` answers `400`. At most 1000 stories are read. The file name is `casos-de-prueba-<project>-<yyyyMMdd>.<ext>`.
