# Requirements document (F1)

Turns the approved backlog into a deliverable the client and the team recognise: a requirements document in Word or PDF, with the structure suggested by ISO/IEC/IEEE 29148 (cover, contents, context, requirements with their acceptance criteria).

`GET /api/projects/{projectId}/requirements-document?format=docx|pdf&includeSources=true|false&language=es|en&template=standard|iso29148` (header `Api-Version: 1`, project permission `STORY_READ`). It answers the file with `Content-Disposition: attachment; filename="requisitos-<project>-<yyyyMMdd>.<ext>"`.

| Case | Answer |
|---|---|
| Project with approved stories | `200` with the file |
| No approved stories | `422 NO_APPROVED_STORIES`, no file |
| Unknown project | `404 PROJECT_NOT_FOUND` |
| Format other than `docx` or `pdf` | `400` |
| No `STORY_READ` | `403` |

`format` defaults to `docx`, `includeSources` to `false`, `language` (the fixed texts of the document) to `es` and `template` to `standard`; an unknown template is the standard one. No AI is used, nothing is stored, no migration.

## What the document holds

1. **Cover**: title, project name, version (`yyyy.MM.dd` of the export), date, domain, number of approved stories and the project description. When the project has more approved stories than the document carries (`RequirementsDocumentAssembler.MAX_STORIES`, 1000) it says so.
2. **Contents**: the project context, and the story codes and titles by priority.
3. **Project context** (only when the project has them): constraints and glossary.
4. **Stories**: only `APPROVED` ones, grouped by priority (critical, high, medium, low) and, inside a priority, oldest first, numbered `HU-001` (`US-001` in English). Each shows its role, action and benefit, priority, points, the quality score (`/100`, the stored assessment or a fresh rule-based evaluation, as in the story lists) and its acceptance criteria (scenario, Given, When, Then). With `includeSources=true` it also shows up to 5 quotes of the meetings it comes from.

## ISO/IEC/IEEE 29148 template

`template=iso29148` lays the same data out in the numbered sections of a software requirements specification. Nothing new is asked of the project, and what it does not record is said so, never invented.

| Section | Content |
|---|---|
| Cover | As in the standard template, with the line `ISO/IEC/IEEE 29148` |
| Contents | The numbered sections |
| 1 Introduction | 1.1 Purpose (the project description), 1.2 Scope (how many approved requirements), 1.3 Definitions (the glossary), 1.4 References (the standard and the discovery meetings) |
| 2 Overall description | 2.1 Product perspective (name and domain), 2.2 Constraints (the project's constraints), 2.3 Assumptions and dependencies (none recorded) |
| 3 Specific requirements | 3.1 Functional requirements (each approved story, numbered `3.1.1`, `3.1.2`..., with its acceptance criteria as the way to verify it and, when asked, its meeting quotes), 3.2 Non-functional requirements (the constraints apply; no others are recorded) |
| 4 Verification and traceability | One line per requirement: priority, number of criteria, quality score and, with sources, number of quotes |

In the Word file every heading carries an outline level, so Word lists them in its navigation pane and a table of contents can be inserted. The file name gets `-iso29148`. The outline is built by `IsoRequirementsOutline` (pure) into `Block`s that both writers draw.

## Design

- `ExportRequirementsDocumentQueryHandler` reads the project profile through `WorkspaceModuleApi`, the approved stories in pages of 200 and their quality, and asks `RequirementsDocumentAssembler` (pure) to lay out a `RequirementsDocument`.
- `RequirementsDocumentPort` writes it. `OfficeRequirementsDocumentAdapter` uses Apache POI (`.docx`, XWPF) and Apache PDFBox (PDF, A4, Helvetica, wrapped text, page numbers). Changing the library means changing that adapter only.
- Hostile text is bounded: control characters are removed before they reach either format, and in the PDF a character the font cannot draw (emoji, non-Latin scripts) is shown as `?` instead of failing the export.
