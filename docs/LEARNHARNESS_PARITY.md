# LearnHarness 0.7.0 comparison and feasible Android additions

## Reference and limits

Inspected upstream `main` at
[`bd74d9d4fba1f4cb6cbd14b14d6a43c83b585950`](https://github.com/amosblomqvist/learnharness/tree/bd74d9d4fba1f4cb6cbd14b14d6a43c83b585950),
package version **0.7.0**. The same revision now pins the 40 bundled instruction/reference files.
This is a source comparison and proposal list, not full feature parity or live acceptance.
Passage-bound clarification is now implemented in the working tree; the other additions remain proposals.
Frozen interoperability fixtures and the desktop transfer fork retain their separate baselines.

The prompt refresh includes revised probing/confidence doctrine, the recorded-side-conversation
appendix and learner-image teaching guidance. Practice now mirrors the five shared fragments.
Clarification now composes the pinned side-chat base, shared voice/accuracy/formatting and final
style plus its Android boundary. Unsupported tools remain denied by the Android appendices.
The extractor projection follows the new composed sections. The auditor retains Android's
same-claim/seen-record safeguards and graph readers, not upstream's ranked-candidate input.

## Suggested order

Effort labels are relative scope estimates, not measured delivery dates.
Upstream paths below are relative to this immutable revision.

| Priority | Addition and user benefit | Minimum Android scope / reuse | Main boundary and effort |
| --- | --- | --- | --- |
| 1 | **Tavily alongside Brave**: another way to enable research. Upstream `src/core/search.ts`, `src/agent/tools/web.ts`, and README list Tavily, Brave, Exa, Firecrawl and Ollama. | Extend `api/ResearchWeb.kt` and existing credential/settings ownership; return the same URL/title/snippet values. Start with Tavily only, not all five providers. | Explicit provider/key selection, no automatic fallback or extra disclosure-free billing; keep existing safe fetch and offline fixtures. **Small–medium.** Track contribution in [issue #4](https://github.com/kkgosu/reasoned/issues/4). Pricing/signup conditions were not verified. |
| 2 | **Implemented: ask about this explanation without advancing the lesson**. Upstream `src/agent/side-chat.ts`, `src/server/side-chat.ts`, `components/side-thread.tsx`. | A separate, bounded clarification history using the existing provider transport and Markdown renderer. It is not the current `ask_user_question` tool. | Snapshot only learner-visible context, never hidden answer/solution commitments; no automatic answer submission or plan progression. Explicit paid requests, cancellation and restoration. **Medium.** |
| 3 | **Show a learner image or a figure from a PDF inside the lesson**. Upstream `src/agent/prompts/teacher/55-images.md`, `src/agent/tools/learner-image.ts`, `src/agent/tools/pdf-figure.ts`. | First support safe image display and PDF crops using `LessonDocuments`, native pickers, `PdfRenderer` and existing image rendering. Add arrows/labels as a later bounded native annotation step. | Size/dimension limits, source provenance, accessible descriptions and explicit image submission to the selected capable model. No arbitrary SVG or JavaScript and no silent vision-model switch. **Medium for display/crop; larger with annotation.** |
| 4 | **Import personal notes directly into the knowledge graph**. Upstream `src/agent/subagents/extraction.ts` has a separate notes prompt/front door. | Reuse bounded document reads and Extractor → Auditor → transactional merge. Notes need their own durable source identity and source-opening UI. | Current `knowledge_sources` points to lesson messages: do not fabricate a teacher message to fit notes into it. Requires a deliberate storage/provenance extension, repeat-import handling and explicit model-cost consent. **Medium–large.** |
| 5 | **Optional specialist model overrides** to control research/extraction/figure cost. Upstream `src/core/settings.ts`, `src/server/settings-body.ts` and specialist callers use role slots. | Reuse model catalog and connection settings; default to the lesson's captured connection/model and require explicit overrides. | Capability/credential validation, accurate usage attribution and no silent billing-source changes. **Medium.** Useful after specialist behavior is stable, not a prerequisite for Tavily. |
| 6 | **Spaced review / flashcards**. Upstream `plugins/flashcards/README.md` and source implement decks, local review and FSRS-6. | A separate native review feature, with local cards/schedules in SQLite; manual review can work without provider calls. Existing Practice is not spaced repetition. | Scheduling, day boundaries, deletion and progress preservation need their own deterministic tests. Do not embed the desktop plugin host or claim FSRS parity from a basic question list. **Large; a separate milestone.** |

**Dictation is an optional convenience, not the first parity priority.** Upstream uses a cloud
speech flow (`components/dictation.tsx`, `app/api/stt/token/route.ts`). Android could first use an
available system recognizer and insert text without sending it, with keyboard input as fallback.
Recognizer availability, locale, microphone permission and whether audio leaves the device must be
honestly disclosed; offline recognition cannot be promised. Existing keyboard dictation may already
cover the user's need without adding app code.

## Clarification implementation limits

Clarify below explanation/solution prose or in text selection opens one conversation per stable
explanation/source hash. It uses `SessionRuntime`'s existing foreground job, writer, provider and
Markdown renderer; there is no second lesson engine or dependency. Send/Retry is explicit and uses
the lesson's displayed model/connection. Open keys/solutions, drafts, thinking and raw model history
are withheld. Completed and incomplete terminal replies are retained; restoration never auto-retries.
Only new raw terminal exchanges enter the teacher's next explicit turn, labeled as assistance rather
than mastery. Main and helper work are serialized rather than concurrently streamed. Local thread
UI histories/drafts/helper usage do not travel in native ZIPs; already-recorded history updates do.
Host tests and Android-test compilation do not establish device or live-model acceptance.

## What not to copy wholesale

- Desktop plugin hosting, Electron/Node workers and arbitrary interactive HTML/JS demos: too much
  machinery and a different trust boundary for a native Android learning app.
- All search providers at once: Tavily is a focused first contribution; normalize the contract first.
- The new Pele diagram renderer merely to match upstream: the existing bounded offline Mermaid
  pipeline remains in place. A renderer migration needs a separate concrete benefit and safety review.
- Automatic background generation, cloud sync or automatic model fallback: preserve foreground-only
  work, explicit transfer direction and the learner's connection/billing choice.

Locally created sessions still use the existing creation/runtime path; native imported lessons have
a narrower advertised tool set. Research/figure additions must not be advertised for native
continuation until their native records, usage and restoration are implemented and tested.
