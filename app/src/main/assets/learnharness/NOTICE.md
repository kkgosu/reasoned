# LearnHarness instruction sources

Source: https://github.com/amosblomqvist/learnharness
Revision: `bd74d9d4fba1f4cb6cbd14b14d6a43c83b585950` (package version 0.7.0).
License: upstream GNU Affero General Public License v3.0; full text in `LICENSE`.
The learning-data skill declares `AGPL-3.0-only` and retains its own license.

The 40 files listed in `SOURCE.sha256` are unmodified upstream bytes at this revision,
with their original repository-relative paths. They include the teaching/practice/shared
fragments, side-question reference fragments, learning-data skill, development guidance,
prompt composition and specialist/compaction sources. TypeScript and Python are preserved
as source/reference, not executed by Android. `.gitattributes` disables newline conversion
for this inventory, including on Windows.

## Active instructions and projections

`AgentInstructions.kt` mirrors upstream `prompt-segments.ts` / `composeInstructions`:
shared base, sorted numeric-prefix role fragments, then sorted shared fragments,
trimmed and separated by `\n\n---\n\n`. Practice omits the teaching base and uses the
five-file shared allowlist: voice, accuracy, mental model, recorded side conversations
and formatting. The active clarification helper separately mirrors upstream
`src/agent/side-chat.ts`: side-chat base, shared voice/accuracy/formatting, side-only style,
then independently authored `agents/side-chat-compatibility.md`.

Clarification reuses `SessionRuntime`'s foreground job/writer and provider/Markdown paths.
Opening a passage is local; each Send is one tool-less call using the lesson's selected
model/connection. A bounded learner-visible projection withholds open answer/solution
commitments, drafts, thinking and raw protocol. Terminal replies are immutable; new raw
exchanges enter the main history on the next explicit turn, using native `side-question`
markers where applicable (delivery design adapted from upstream `src/core/side-chat.ts`).
Helper explanations are assistance, not evidence of understanding. Private UI histories,
drafts and helper usage stay in local checkpoints, not native ZIPs; recorded main-history
exchanges do travel with the lesson. Android serializes foreground work rather than running
the main teacher and helper concurrently.

The app appends independently authored `agents/android-compatibility.md` or the relevant
native teaching/practice appendix. These boundaries remain authoritative for available
tools, permissions and billing. New upstream image instructions do not add `show_image`,
image annotation, PDF cropping, background jobs, interactive demos or arbitrary file access.
Probe assessments follow the updated evidence-driven doctrine: no forced failure or
fabricated untested floor/ceiling. Confidence and graph coverage are not mastery evidence.

Four local generators project five specialist/compaction prompts:

- `scripts/update-extraction-prompts.py`: session extractor and auditor. The extractor
  follows the upstream composed `EXTRACTION_CORE` sections; no notes-import workflow is enabled.
- `scripts/update-visual-prompt.py`: base Visual Maker instructions, not image/PDF extensions.
- `scripts/update-research-prompt.py`: isolated Researcher instructions. Android still denies
  PDF/web reader proxies and uses its existing bounded foreground search/fetch tools.
- `scripts/update-compaction-prompt.py`: compaction template, replacing only the plan and
  transcript interpolation slots with local placeholders.

Generators write UTF-8/LF. `node scripts/check-agent-prompts.mjs` (Node.js 24+) verifies
all source hashes and compares the five projections against isolated evaluation of the
pinned prompt declarations, without importing agents, stores or starting provider work.
Android composition/hash and legacy-session regression tests remain under `androidTest`.

The upstream auditor assumes pre-ranked candidates; Android still supplies findings only
and advertises its existing paginated graph readers. Its separate capability note makes
this difference explicit. Same-claim identity and seen-record checks remain in force;
this refresh does not implement ranked candidate retrieval or relax graph validation.

## Separate historical adaptations

The initial bundled source revision was `0795ef197cca04f6a8e7d50d10ed4dc71bd1a0cc`.
The ChatGPT payload/terminal adaptation in `api/ResponsesProtocol.kt` still derives from
that revision's `src/agent/chatgpt-stream.ts`; this refresh does not re-port the protocol.
Frozen native interoperability fixtures and the separate desktop transfer fork retain
their own recorded baselines. No persisted learning format, transfer contract, SQLite
schema, provider selection or billing source changes as part of this instruction refresh.

The upstream root `AGENTS.md` is archived contributor guidance, not an Android teaching
prompt or this project's contributor instructions. The learning-data skill and specialist
source modules are not appended to classroom prompts. Learner preferences remain local data.

Preserve attribution, license and applicable corresponding-source obligations when
distributing. Reasoned's first-party code is AGPL-3.0-only; third-party code retains its
own notices and licenses. Source/prompt parity is not full runtime feature parity or
live-provider acceptance.
