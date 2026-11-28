# Reasoned — Android architecture

## Scope and current implementation

This document separates **implemented phases 0–4** from **future feature design**. The mock
classroom and Canvas graph retain independently authored illustrative fixtures. Phase 4 adds an
independent, opt-in OpenAI runtime and durable local sessions; it does not turn the sample graph
into learner evidence. Phase 5 implements dependency plans and persistent knowledge
extraction/storage. Its offline emulator regression fixtures now execute successfully; live-model
and broader device acceptance remain pending (see `docs/RELEASE_CHECKLIST.md`). The owner's go-ahead
after graph refinements clears the prior visual-review gate for this implementation; live-model
smoke testing remains opt-in and was not performed.

Phase 7 implements knowledge-aware Practice and an isolated foreground Researcher with opt-in
Brave/public-page tools. PDF/text attachments now use local SAF snapshots and bounded source reads. Release preparation previously passed a
76-test offline suite on API 36. The package-refactor run executes 77 tests: 74 pass and three
pre-existing prompt-projection/code-inset failures also reproduce on unmodified `eee613a`
(see `docs/RELEASE_CHECKLIST.md`). Shared native styles
center only ordinary action-button text; navigation/disclosure rows, chat titles, labels, prose and
input remain start-aligned. Multiline fields use top alignment; single-line fields use vertical
centering. Styles also
provide padded, bounded ripple hit areas, including toolbar icons and list rows. Layout fixtures
exercise all 25 screen/row/dialog/toolbar layouts at 320/600 dp, up to 200% font scale and RTL.
A second pass exposes initially hidden content and checks screen gutters and text height, accounting
for component-owned gutters and horizontally scrolling formula/control viewports. Chat gutters are now owned by individual components rather than the
RecyclerView, allowing horizontal table content to reach the viewport edges. These are structural
checks, not screenshot-based visual acceptance; dynamic screen/source review coverage is recorded
in `docs/RELEASE_CHECKLIST.md`. Live provider/web, minimum-API and full device acceptance remain
separate gates.

The app is standalone, Kotlin-first, traditional Views. It is not a web wrapper, LearnHarness client, Mastodon skin, or Pi host. It executes its own Kotlin learning runtime locally and can call OpenAI's Responses API directly with the learner's API key or an explicitly authorized ChatGPT plan connection. No custom backend, Node.js or remote agent runtime is part of the design.

Current single Gradle application module:

```text
app/src/main/java/com/kkgosu/reasoned/
  MainActivity.kt             AppKit activity, drawer and root navigation
  ReasonedApplication.kt      Application-owned dependencies and foreground lifecycle
  fragments/                  Public no-argument AppKit screens
  api/                        Provider wires, Responses HTTP/SSE, research HTTPS and ChatGPT OAuth
    Providers.kt              Provider registry from the asset and connection ids
    ProviderTransport.kt      One HTTP call, base URL, auth header and error mapping
    ChatWire.kt               OpenAI Chat request translation and stream parsing
    AnthropicWire.kt          Anthropic Messages request translation and stream parsing
    GeminiWire.kt             Gemini request translation and stream parsing
    WireResponse.kt           Shared Responses-shaped response accumulator
    OpenAiProvider.kt         HTTP requests, catalog retrieval and cancellation
    ResponsesProtocol.kt      Bounded SSE assembly and ChatGPT payload projection
    ChatGptAuth.kt             Registration, token lifecycle and account operations
    OAuthIdentity.kt          PKCE and verified JWT identity
    LoopbackSignIn.kt          Bounded loopback callback parsing and cancellation
  controllers/                Foreground learning, extraction, research and visual workflows
    SessionRuntime.kt         Commands, coroutine lifetime and durable tool execution
    SessionRequests.kt        Instructions and provider request construction
    SessionState.kt           Probe handoff and bounded transcript append
    ToolSchemas.kt            Strict role-specific tool contracts
    RuntimeTools.kt           Independent completed-response/tool validation
  model/                      Session/question/checkpoint, plan, graph and result values
  storage/                    SQLite owner, knowledge SQL, encrypted credentials and model catalog
  ui/
    adapters/                 Stable-ID lesson rows and disclosures
    views/                    Graph/diagram gesture views and runtime IME layout
    graph/                    Graph layout geometry and camera mathematics
    diagrams/                 Isolated offline WebView renderer and diagram validation
    text/                     Native Markdown/math, diagram spans and error presentation
  utils/                      Shared bounded JSON accessors
app/src/main/res/
  values/                     Dark palette, dimensions, text/widget styles, strings
  font/                       Bundled licensed fonts and platform family resources
  layout/                     Shared AppKit toolbar shell, home, style specimen
  drawable/                   Minimal shapes, ripples and independent launcher mark
app/src/main/assets/licenses/  Dependency/font notices
app/src/androidTest/           Kotlin navigation/restoration/font checks; no screenshots
```

- Minimum API **26**, selected for native XML font-family resources; compile/target API **36**, available locally and validated on Android 16.
- Java 17 compile compatibility; **all first-party application and test source is Kotlin**. AGP 9.3.3 supplies built-in Kotlin support; no redundant Kotlin Android plugin is added.
- AppKit **1.5.3**, LiteX RecyclerView **1.2.1.1**, platform widgets. No Compose, AppCompat, AndroidX Navigation, Hilt or Material Components. `Theme.AppKit` inherits Android's platform Material-era widget theme; that is not the Material Components dependency or a Material 3 visual design.
- Coroutines **1.10.2**, native `findViewById` (ViewBinding disabled) and maintained **OkHttp 5.4.0** (overriding AppKit's old transitive 3.14.9). The newer 5.5.1 AAR requires compile API 37, so 5.4.0 retains the verified API-36 baseline. SQLite and versioned LearnHarness instruction sources now support the real runtime; no generated-code renderer is enabled.
- INTERNET permission enables explicit OpenAI and learner-permitted web research. No backend,
  session-cookie authentication or bundled credentials. Official ChatGPT browser OAuth is optional
  alongside BYOK. Cleartext and automatic HTTP retries are disabled. OpenAI redirects are disabled;
  the separate public web reader follows bounded HTTPS redirects after validating every destination.
  Backup/device-transfer exclusions cover sessions/settings as well as the no-backup credential
  file.

## Practice and research: phase-7 implementation, build-only

Practice reuses the same runtime/transcript/composer/checkpoint and unchanged upstream practice
fragments; it does not fork a second session engine. The selected graph snapshot and attempts
are learner material/evidence, never a mastery score. Strict phase schemas enforce one active
`problem`, immutable hidden solution, model-judged `conclude`, and explicit native next-problem
permission. Public reasoning summaries are suppressed in practice to avoid solution spoilers.
Model prose adherence (hint quality, legitimate conclusion and fresh-surface transfer) is not a
native correctness oracle and needs live evaluation. Local dismissal needs no inference and keeps
unsent work. Additive checkpoint keys preserve existing sessions without another database migration.

Research has an independent context and only `web_search`/`web_fetch`; parent history is not copied.
Session-level permission is controlled only by native UI. The Brave key uses a distinct
`CredentialStore` alias/no-backup ciphertext, never the session's provider credentials. Brave
headers
are restricted to its fixed search endpoint, with redirects denied for authenticated search.
Page fetching has no cookies, proxy, scripts, file access or PDF fallback. URL checks include IP
literals (OkHttp can bypass Dns for these); the socket Dns hook rejects any private/special-use
answer, preventing a preflight check/second-resolution gap. Every redirect re-enters that policy.
Decompressed bodies are capped at 1 MiB and inert jsoup text excerpts at 8000 characters.

Research limits: one per action, four saved reports per session, eight model calls / three
searches /
three reads within the parent's foreground timeout. Completed request usage persists stage-by-stage;
Brave charges are not included in model token totals. An interrupted result is saved before
starting,
so restoration cannot silently replay a half-finished research job. Final source URLs must have been
read; source title/URL/retrieval time/excerpt/hash persist alongside the brief. A native offline
source
screen displays excerpts as selectable plain text. Web data never grants tools, account changes,
permissions or billing changes. These are native boundaries, not a guarantee against all model
misinterpretation of untrusted prose. Reports and practice rows are not graph-extraction passages.

## Passage-bound clarification

`RuntimeSessionFragment` offers Clarify under completed explanation/solution prose and in native
text selection, including Markdown table text. Stable display IDs plus a source hash bind one
conversation to an explanation; selecting another passage in it changes the active quote, while
submitted questions retain their own quotes. A changed/replaced source cannot reuse the old anchor.
The fullscreen `SideChatFragment` uses AppKit navigation and the same Markdown/LaTeX renderer.

`RuntimeSession.sideChats` is an additive private checkpoint field, not another lesson engine,
SQLite schema or repository. `SessionRuntime` owns opening, drafts and one tool-less provider call
per explicit Send/Retry, using the lesson's displayed model/connection/effort. Its existing writer,
foreground cancellation, draft flush and credential-forget paths apply. Main and helper generation
are serialized. Opening or restoring never requests inference; pending replies recover as interrupted.
Partial/failed replies and reported usage survive; retries append instead of replacing terminal text.

Context is a quoted learner-visible excerpt, not raw model/native history: recent prose, submitted
answers/revealed references, the anchor, and open question/problem statements without their keys,
private explanations or solutions. Drafts, internal thinking, file data and hidden commitments are
excluded. Requests cap input at 200 KB, question/quote at 4,000 characters and reply at 6,000;
at most 16 explanation threads and 32 messages per thread, with a bounded history budget.
Non-solving behavior is prompt doctrine, not a guarantee that a model cannot infer an answer.

On the next explicit main turn, only unshared terminal exchanges are appended as labeled raw
historical assistance. Legacy protocol receives quoted user-context records; native history receives
hidden `side-question` markers, neutral to pending questions, retry/continuation, plans and evidence
projection. History and local delivery flags commit together. Helper replies never call `afterTurn`,
submit answers, change lesson phase/plan or enter graph passages. Main, extraction and compaction
instructions distinguish received assistance from the learner's independent understanding.

Local thread UI histories, drafts and helper usage are excluded from native transfer, with a notice
in the export/send selector. Exchanges already recorded in the main native history are included.
Deletion clears the parent checkpoint and archived versions, including clarification data. The debug
sample provides a labeled authored helper through the same runtime, saves its drafts/history and
bounds its saved Bundle without provider calls. Device/live-provider acceptance remains separate.

## Navigation and lifecycle: implemented

`MainActivity` extends the actual AppKit `FragmentStackActivity`. It installs `HomeFragment` only when `savedInstanceState == null`; otherwise AppKit/platform fragment restoration owns the stack. Fragments have public no-argument construction. `Nav.go` opens the style reference, sample session or proposition details; toolbar/system back and `Nav.finish` return.

All screens use `ToolbarFragment` with a small shared XML shell that supplies AppKit's required `toolbar` and `appkit_content` IDs. The root is `FragmentRootLinearLayout`, leaving inset handling with the library instead of duplicating system-bar-height calculations. No custom back dispatcher or parallel navigation state exists. The manifest opts into modern back callbacks; AppKit handles API-specific predictive back. Ordinary navigation uses AppKit's default transitions. Drawer destinations retain Home underneath; `Nav.go` also supplies AppKit's toolbar-back argument. Graph search alone uses the custom-transition hook for a Mastodon-style search-bar expansion/collapse. On API 30+, a native WindowInsetsAnimation callback follows IME bottom insets; API 26–29 retain native adjustResize behavior.

Normal activity recreation is **not** suppressed with `configChanges`. XML views have stable IDs; the platform preserves the sample EditText draft and ScrollView state. AppKit saves container IDs and restores its stack, including hidden previous screens. Tests exercise recreation with two entries and returning to one. Actual process-death recovery must be checked by backgrounding, killing the background process and restoring the existing task—not force-stop/data clearing, and not a new explicit standard-activity instance.

Future screen arguments contain stable domain IDs, not mutable sessions, bitmaps, API keys or full transcripts in Bundles. Durable lesson state belongs in SQLite/files; saved view state handles transient presentation.

## Structure boundaries: add only as each feature arrives

Retain one module until a concrete build/ownership need requires more. Package by responsibility, not an up-front framework:

```text
UI (AppKit fragments, holders, Canvas views)
             ↓ state snapshots / explicit learner actions
Session controller + educational domain rules
             ↓                        ↓
Kotlin agent runner / tools       Concrete SQLite/file stores
             ↓
Provider HTTP adapter / approved local tools
```

- **UI:** renders state and sends learner actions. No provider calls, tool execution or graph merging in holders or Canvas drawing.
- **Educational domain:** learning phases, question/answer contracts, dependency-plan validation, evidence and deterministic graph validation. Keep these Kotlin rules free of Views and network I/O.
- **Session execution:** real and debug sample sessions use the same `SessionRuntime` and `RuntimeSessionFragment`. The sample substitutes an authored local `ModelProvider`; turns, native question contracts, cancellation and persistence use the normal runtime.
- **Providers/tools:** narrow boundaries where substitution is real (fake provider versus network provider). Prefer a concrete store/controller and constructor parameters; no generic repository, plugin registry or DI container for one implementation.
- **Persistence:** SQLite transactions now couple session checkpoints, message identities, questions and accepted answers; app-private files will hold later documents/artifacts. Each entity has one owning writer; derivation never silently overwrites evidence.

Do not reproduce the reference's HTTP routes, six-system framework, barrels or synchronous Node filesystem stores. Preserve their useful separation of rendering, execution and evidence ownership.

## Lesson rendering: phase 2 implemented

Mastodon's typed `StatusDisplayItem`/holder pattern is the engineering reference, not code to translate. `LessonDisplayItem` has concrete text, formula and answered-question types; `LessonAdapter` binds specialized holders using AppKit `UsableRecyclerView.Adapter` over LiteX RecyclerView. More row types arrive with actual renderers, not empty scaffolding.

`MockLesson` is now a debug-only fixture owner and local `ModelProvider`, not a second learning engine. It seeds a native probe with the authored Markdown/LaTeX specimens, then supplies canned `probe_done`, `plan_init`, prediction and reveal-before-check responses through the real runtime. The sample assessment has three explicitly synthetic strands, not learner evidence. The separate `LearningSessionFragment` and its XML layout were removed.

The sample has its own `SessionRuntime` and in-memory `SessionStore` (SQLite's null database name). It never replaces the application's live provider, writes into real sessions/knowledge, starts extraction, reloads accounts or fetches models. Model/billing controls cannot start network work. The application owns the fixture across navigation/recreation; an activity Bundle saves its versioned native record and draft/selection/confidence/reveal state for local task restoration. A 40-message UI ceiling bounds that Bundle. Old fixture revisions start fresh; no force-stop/fresh-task durability is promised.

Sample and real screens share AppKit visibility hooks, dock, native question/answer projection, Markdown renderer, IME handling, bottom fade, down-arrow control and send-follow scrolling. The fragment resolves its fixed child Views once per view creation, keeps them in a private lifecycle-owned field cache, cancels button animation and releases the cache in `onDestroyView`; render, draft and scroll callbacks do not repeat tree searches. Hiding/backgrounding cancels work. Opening/restoring never requests a response. Stop obeys the native runtime's interruption law: a stopped ordinary reply requires a new learner message, rather than the deleted mock's chunk-offset Resume behavior. A short cancellable local provider delay permits testing Stop without network access.

The dock remains a transcript sibling; teaching checks require explicit reveal, and collapsing preserves controls and model state. The transcript stays visible with the IME, with AppKit owning system-bar/keyboard insets. Authored sample equations use the same Markwon/LaTeX renderer as real content. Visual targets and historical captures are in DESIGN_SYSTEM.

- Stable IDs derive from persistent block/tool identities, never list positions or collision-prone string hashes alone.
- Project session events into display items separately from agent execution.
- Bind specialized holders; clear stale state/listeners when rebound. View state must not be the only copy of answers or tool status.
- Append/replace the changing block with targeted insert/change notifications and payloads. Coalesce streaming deltas; don't rebuild the transcript or reparse all Markdown on every token.
- Auto-follow only while the learner is already near the bottom. Preserve a reading position during streaming.
- Teacher output reads as a document in Source Sans 3; mono is UI/code, CMU is prominent titles. Formulas/diagrams are integrated content. Android-sized baselines gate the real runtime.

The question/composer dock is a **sibling of the transcript**, not a recycled transcript row. One persistent shell changes content between composer, choice/free-response/reasoning, practice and pending feedback. State is keyed to question identity: selected options, confidence and unfinished reasoning survive expansion, collapse, rotation and navigation. Probe questions open; teaching checks offer explicit reveal. Native multiline entry uses a touch submit control rather than desktop Enter-only assumptions. Handle IME/system insets once at the containing screen.

## Educational state and knowledge: phases 4–5, 7

The educational sequence is **Probe → Plan → Teach → Practice**:

1. Probe defines a concrete goal and what the learner already holds, including uncertainty and misconceptions.
2. Plan validates the minimal dependency route from current understanding to the goal. Reject invalid IDs, missing prerequisites and cycles; persist stable identities and edits.
3. Teach advances one reasoning step at a time. A check must land before building on that step; use the learner's reasoning to repair misunderstandings.
4. Practice checks independent application and transfer, preserving attempts and reasoning rather than only a score.

The **session plan** is temporary teaching scaffolding. The **persistent graph** holds propositions, reasoning relationships/chains, citations and message-level provenance across sessions. Never turn every plan node into a knowledge claim automatically, and never store learner confidence as objective truth.

Extraction reads bounded transcript evidence. An Auditor proposes identity matches conservatively. A deterministic merger validates IDs/references, rejects malformed changes, applies approved changes transactionally and preserves source evidence and user corrections. Deduplication, coverage checkpoints and replay protection must be testable without a real model. Partial sessions should contribute evidence; a “finished session” is not required.

## Plans and persistent knowledge: phase 5, build-only acceptance pending

`StudyPlan` stores stable lowercase node IDs, titles/summaries, prerequisite edges and a monotonic
version in the session checkpoint; old plan tool arguments remain in protocol history. `plan_init`
uses structured JSON and validates duplicates/endpoints/self-loops/DAG cycles before committing.
The first plan pauses for explicit approval; persisted `planApproved` lets mid-lesson rewrites
continue teaching without another barrier. Rewrites replace structure, not a completion ledger.
Current/visited positions derive only from tagged question calls and are never mastery assessments.
Each accepted `plan_init` also appends a persisted PLAN row with a Mermaid diagram generated from
its validated nodes/edges, not from optional model prose. Labels are escaped and node IDs are
app-generated; PLAN rows are not teaching evidence. The native Learning plan page renders the same
structure (including older saved plans) and keeps the textual dependency list as an accessible
fallback. The plan page observes the active session's plan/position changes without starting work;
its Mermaid preview adds presentation-only current/visited/upcoming styles. Saved PLAN rows remain
monochrome. Approve plan confirms directly without a second dialog. While awaiting approval, the
existing composer accepts revision requests and switches its
action from approval to Send plan changes. Before the first approval, persisted `planPending`
survives generation/reopening/interruption: revised plans and plain clarification replies still
require approval, unsent edits cannot be approved, and question/figure/finish tools are denied.
Older checkpoints infer prior approval from an existing plan without pending approval. Retry after
an interrupted revision restores plan review without replaying generation.
Plan/revision prose is excluded from canonical teaching evidence; there is no automatic
plan→knowledge conversion.

`KnowledgeExtraction` owns one app-wide foreground job, independently of the teaching command. The owner chose LearnHarness's hybrid dispatch: after a completed teaching turn, 4096 estimated uncovered tokens trigger extraction; the session menu can request it earlier. Estimates are ceil(chars/4) over the exact teacher-prose view, not provider context usage. Each run snapshots its initial passages, greedily batches without splitting messages and stops on an unprocessed-batch failure; earlier committed batches remain covered. Opening/restoring sessions never dispatches. MainActivity foreground changes and credential removal cancel stage requests; cancellation/failure cannot checkpoint a partial batch. No server/service/background-resume promise, parallel writer pool or additional provider/model defaults were added.

Only completed canonical assistant text is eligible. New checkpoints explicitly mark validated rendered response-row IDs, including responses assembled from several final SSE message items. Legacy checkpoints recover only exact canonical text matches against protocol history; ambiguous older combined rows are not claimed as covered. Learner answers/confidence, question/tool records, interrupted deltas and plan JSON are excluded. SHA-256 passage coverage includes source message identity and exact text. The Extractor sees an uncovered batch plus previously extracted claims/arguments from that source. The Auditor sees findings and paginated graph-read tools, never the raw transcript; links must target existing nodes it actually read. Both stages use the source session's captured model/effort/connection. Per-stage completed-response usage is persisted separately and disclosed alongside teaching usage; interrupted usage remains potentially unreported. Stage errors never change the teaching session into an extraction error.

The deterministic merger resolves only explicit audited identity links or exact statement equality,
never fuzzy name similarity. First-created labels/statements remain unchanged; subsequent phrasings
join aliases and provenance. Assertions retain exact `(session,message)` sources with SQLite foreign
keys. Within each loaded snapshot, references to the same `(session,message)` share one immutable
source value and passage string; no source cache survives into the next snapshot. Reasoning chains
are the stored structure. A single-premise chain projects to a direct premise→conclusion edge; multi-premise chains retain invisible, unpickable implication junctions.
Junctions are excluded from search and summary navigation. Endpoints and post-identity DAGs are
validated independently of model output. A single SQLite transaction writes nodes, aliases, chains,
source anchors and all batch coverage; duplicate coverage is a no-op. Bounds are 32 new
propositions/48 chains per batch, 12 premises per chain, 2000 stored propositions/4000 arguments, 3
extractor or 16 auditor steps and 180 seconds per batch, with inherited transport/context limits.
Oversize/invalid input fails visibly, not by dropping evidence.

Home/search/details now read the persistent graph, with an honest empty state. The authored graph
remains a separate menu destination. Existing Canvas/GraphLayout code projects bounded birth-session
communities; denser clusters use deterministic sunflower placement off-main. Selecting a proposition
and tapping its anchored label opens a native summary screen modeled on LearnHarness: name,
statement and distinct source-chat titles. Source links open the first recorded evidence message for
that chat without starting another request; excerpts and mechanical reasoning/related-node sections
are not shown. No extraction disclaimers are displayed on this screen. Source-chat rows span the
full viewport with bounded ripple feedback and 24-dp text gutters. Practice/sample-lesson actions
remain in the summary toolbar menu. `learning_context` supplies up to 24 goal-ranked propositions
and bounded source IDs for later sessions, explicitly without an inference of learner understanding.
Manual correction/deletion UI, full-history management, specialized rich diagrams and separate
model-role settings are not part of this phase.

Validation: APK/test-APK compilation and lint, pinned-source hashes and an offline smoke check of the actual SQLite DDL pass. Instrumentation fixtures cover plan failures/position, additive migration, atomic/replay-safe merging, identity-collapse rollback, immutable evidence, hybrid dispatch, source privacy/billing, cancellation and coverage; these are compiled only, not device-executed. Live extraction accuracy, source-link/plan UI journeys and enlarged-text behavior remain unverified.

## Agent runtime and prompts: phase 4 implemented

`ReasonedApplication` lazily owns one `SessionRuntime`, a concrete SQLite store and a Keystore
credential store. The graph/mock screens do not initialize the runtime or send requests. A native
DrawerLayout wraps AppKit's existing stack/inset owner, with New session, Knowledge graph, recent
sessions and a pinned Settings entry; the library handles drawer scrim, gestures and back. Settings
opens focused Providers & models, Learning preferences and About & privacy pages. About's single
update button explicitly checks GitHub and downloads a newer signed `app-release.apk` via OkHttp.
Release metadata and APK size are bounded; only this repository's exact HTTPS asset URL is accepted.
HTTPS CDN redirects are allowed without HTTP downgrade. SHA-256 is checked against GitHub metadata
before a private-cache FileProvider grants read-only APK access to Android's installer. Package
name,
release version and increasing version code are checked before handoff; Android enforces signing-key
compatibility and user/unknown-source approval. Checks/downloads share the page's foreground scope;
partial files are removed on cancellation/failure and a verified APK is cached for explicit retries.
New session
collects the goal; the explicitly disclosed Start session action creates its local checkpoint and
requests the first teaching step in one tap. An argument consumed before loading triggers that first
request only after the checkpoint opens successfully; saved-session navigation and activity
recreation never replay it. The underlying runtime create operation remains local for callers that
only need a checkpoint. Only Start session, Start on a previously idle session, Send, explicit
Retry, first-plan approval or Next problem initiates learning generation. Within that foreground
action, automatic Probe→Teacher handoff, bounded local tool correction and context summarization can
make additional same-connection requests. Account/model discovery can make separate authenticated
requests. API model IDs are user-entered; ChatGPT connections automatically load the active
account's model catalog on the Providers screen and show full-width radio rows with display names,
saving selected slugs per connection. Refresh is explicit; account changes cancel the previous load
and discard its rows. No catalog request is required to create a local session, and there is no
assumed default or unverified account-access claim. The newest 30 saved sessions are browsable; full
history management is later work.

`RuntimeSessionFragment` uses its own native composer layout with the shared `LessonAdapter`, not
`MockLesson` or a parallel renderer. Native Markwon spans render standard Markdown and
inline/display LaTeX in transcript, questions and choices, without web-based document UI or a remote
image loader; only fenced diagrams use the isolated offline rasterizer described below. Typed prose
blocks have monotonically allocated IDs; streaming replaces only the current block, at most once per
100 ms. Accepted questions and answers both enter history; older missing questions are reconstructed
from SQLite evidence without rewriting protocol context. Written answers are displayed once, not
duplicated as answer plus reasoning. One pending question holds free-response or 2–32 choices,
question reasoning, optional reading thoughts, explicit `dontKnow`, applicable confidence in
20-percent steps and collapse state. Prober questions open automatically. Teacher `type: predict`
opens before teaching; `type: check` arrives collapsed after teaching. A check's separate
`thinkingWhileReading` field remains available while its question is collapsed; question-answer
reasoning appears on reveal. Ungraded `type: ask` opens immediately with no plan tag or key.
Legacy saved questions without a type preserve their previous arrival/collapse state. The transcript
remains visible when editing; a separate scrollable
question panel leaves a persistent answer/Send dock above the IME. An ephemeral native progress row
after the last transcript message shows generation, including while waiting for first text; it is
not stored as lesson content. The question panel keeps the existing rounded outline, and question
arrival uses bounds/fade motion. On API 30+, final AppKit bottom padding is deferred while an IME
animation is active; native animation-frame insets resize the viewport without an initial jump,
and AppKit resumes ownership at animation end. No separately timed keyboard animator is used.
`RuntimeSessionLayout` adds 50 dp to the expanded question panel by redistributing native weighted
transcript/panel heights, capped by the available transcript space; total height and composer space
remain unchanged. Collapsed layout is unchanged. Layout and synthetic IME show/hide regression
fixtures are compiled; APK/test-APK compilation and lint pass, with device motion still unverified.

Answered questions render as one typed native card reconstructed from the existing question/answer
evidence, including legacy sessions: question, outlined options, selected/correct marks, a six-color
confidence rail, learner thinking and Why disclosures. The learner selects multiple choice (`probe`/
`quiz`) or free recall (`recall`/`explain`), at creation or from Question format for future
questions. Pending questions retain their original mechanic/commitment. Graded tools commit the
explanation/reference and exact answer key before submission; neither is rendered in the pending
dock. `ask_user_question` is separate and ungraded, with a written Other response allowed; graded
choices require selection or explicit don’t-know. `QuestionContract` separates option labels from
stable values, supports single/multiple selection, additional details and clarification
descriptions. The dock creates native radios or checkboxes for every option, not four fixed views.
Selected values survive drafts/reopening; returned selections carry original value, label and
one-based index. Grading uses exact set equality with committed values, independent of labels/order;
saved label-only questions retain their original identities. Free responses reveal the reference but
receive no automatic semantic verdict. Legacy/explicitly ungraded questions have no correctness
badge. Learner bands and thin separators distinguish authorship without chat bubbles.
Reasoning-capable models request `reasoning.summary=auto` unless effort is off/none. Only completed
provider `summary_text` enters collapsible THINKING rows; encrypted content remains opaque. THINKING
rows never become graph evidence. AppKit toolbar state is applied in onCreateOptionsMenu and
refreshed via the fragment's invalidateOptionsMenu, not the unused platform preparation hook; graph
Stop is visible only while extraction actually runs. Manual extraction with no eligible passages
reports why instead of implying a new graph was created. Build-only verification; UI/live acceptance
remains pending.

`ToolContentPresentation` repairs a fresh native CommonMark/LaTeX presentation tree for
tool-authored questions/options/references and newly revealed practice solutions only. It uses the
installed renderer's command vocabulary for recognized swallowed JSON prefixes/extra escaping, and
conservatively recovers document newlines with corroborating evidence. Native code boundaries (
including nested fenced/indented code), link destinations, TeX comments, native environment/substack
rows and physical display newlines remain literal. Ordinary assistant prose and learner responses
are not passed through this recovery. This is bounded best-effort recovery, not a full upstream
content-reader port; unsupported/ambiguous formulas may remain source. Saved tool arguments, option
values, answer keys, learner facts and grading are never rewritten. Historical answer cards use
their saved question contract, not a join by rendered labels. Build/lint and fixture compilation
only; no device/live acceptance has been run for this refinement.

The rounded runtime composer exposes Send/Stop, session model, thinking level and context snapshot.
Model discovery stays on the session's saved connection; selection never generates or changes
billing. The API picker intersects the fetched IDs with known Responses capabilities; an
existing/manual model remains usable. ChatGPT uses its account-scoped model names/slugs. Capability
metadata (42 exact IDs, context windows and supported wire reasoning efforts) is generated from
pi-ai 1.4.0 with `scripts/update-model-catalog.mjs`, not guessed from model-name prefixes. The asset
records its source version and SHA-256. The generator reads flattened model.id values, not pi-ai's
internal chat:-prefixed catalog keys; exact API IDs therefore resolve their levels and capacity,
including gpt-6.1-sol. Unknown models offer only Auto and unknown capacity. Successful model lists
are cached in local preferences by connection and shared between session/Providers pickers; opening
a picker reuses the cache, while Refresh models explicitly fetches/replaces it. Failed refresh
preserves the prior cache; replacing/forgetting an API key or signing out/resetting plan connections
invalidates the associated UI cache. It contains names/IDs only, never credentials. Auto omits
reasoning.effort; an explicit supported level is checkpointed and sent on the next request. The
context ring uses last completed request input usage divided by catalog capacity, not accumulated
billing tokens or an invented live tokenizer; its dialog also shows saved input/output token totals
and explains the snapshot, unknowns, automatic summary costs/date and independent archive safety
bounds. Text composer controls use rounded-button feedback; icon-only actions use fixed-radius
circular ripples on 48-dp targets. Toolbar navigation uses the native Material toolbar style and
overflow keeps a 48-dp minimum target; neither ripple scales an oval mask to a tall toolbar's bounds.
The context button's ripple has a transparent resting background, so it does not hide the ring. Account details/Manage usage moved into this
dialog instead of an always-visible plan button.

The Prober diagnoses before `finish_probe` commits the pinned structured `assessment`: one
`{strand, assessment}` per dependency strand plus an optional overall summary. Assessments record
reliable floor, ceiling, misconceptions and what teaching should build from, not a syllabus.
They persist as ASSESSMENT rows/checkpoint data, never teaching evidence. The Teacher receives
them in protocol history and `learning_context`. A successful `finish_probe` acknowledges the call,
resets phase-local answer/context counters and immediately continues with Teacher instructions/tools
within the same foreground action. There is no intermediate route approval. Legacy route checkpoints
migrate locally on open without making a request; an interrupted handoff stays Teacher on retry.
The assessment is not a dependency-validated plan or extracted knowledge. The Teacher writes a
validated
StudyPlan, pauses for explicit approval and tags later questions with its stable node IDs. The
Teacher checks one reasoning step at a time, can repair via another question, and ends with a
summary, never a mastery certification. `dontKnow` answers contain neither confidence nor an
incorrect verdict; free recall and ungraded answers also omit confidence. Answer cards retain
question-thinking and reading-thinking as separate disclosures. Prediction references stay tucked
behind Why after submission. `learning_context` reads current-session state and explicitly selected
practice material, not an automatic preview of prior proposition statements. Probe/Practice can read
saved graph organization through `list_sessions` (birth-session metadata/counts) and
`list_propositions` (names born there only). No old transcripts, proposition statements or
sample-graph contents are returned. Both are read-only, parameterized SQLite queries; prior coverage
is not learner mastery. Teaching has no direct graph mutation tools; no filesystem, shell,
arbitrary network, code-execution, graph-write or remote built-in tools are available.
`AgentInstructions.kt` loads unmodified LearnHarness Prober/Teacher sources from
`assets/learnharness/`, using upstream's base → sorted role fragments → sorted shared appendix
order. A separate `agents/android-compatibility.md` maps current tool names and states unavailable
tools/rendering; it does not rewrite source fragments. The independently written v1
prompts/reasoning-check skill were removed. Practice uses its original role fragments; the
learning-data skill remains inactive. Extractor/Auditor constants are projected from the preserved
specialist source into
separate active stage assets; TypeScript itself is never executed by Android. The current 40-file
instruction pin is LearnHarness 0.7.0 at `bd74d9d4fba1`; runs record
`learnharness-bd74d9d4fba1-v12`. Original `1`, `0795ef197cca` v1–v10 and the prior `bd74d9d4fba1-v11`
legacy sessions adopt it on an explicit generation without losing transcript/commitments or changing
model/connection. Practice mirrors the upstream five-file shared allowlist. Clarification separately
composes its pinned base, voice/accuracy/formatting and final style, then its Android boundary.
Image annotation/cropping remain unavailable. Separate
Android notes retain the actual tool contracts, evidence-driven probing, strict graph identity and
permission/billing boundaries. Frozen interoperability baselines are unchanged. Offline prompt
projection validation is `node scripts/check-agent-prompts.mjs` (Node.js 24+).
Local AGENTS.md preferences are editable in Settings → Learning preferences and snapshotted as a *
*user** message at session creation, not elevated instructions or permissions.

The Responses adapter uses the fixed HTTPS OpenAI endpoint, `store=false`, stateless input history and opaque completed reasoning items (`reasoning.encrypted_content`). Only a validated `response.completed` can commit model context/tool effects. The fixed-endpoint transport validates SSE framing rather than rejecting a valid stream because of its Content-Type label: only data, comments and standard event/id/retry fields are accepted; ordinary JSON/HTML responses are not a fallback. Partial arguments never execute. Native checks independently enforce tool/role allowlists, exact argument keys/types, choice/route bounds, one call per response and replay IDs; unknown output types, refusals, incomplete/EOF/malformed streams and over-budget responses stop visibly. A mutex serializes commands and checkpoints; the deterministic fake provider uses this same runner.

Bounds: eight main-provider steps and 180 seconds per learner action, including handoff and at most
two correction attempts for invalid local question/plan calls. These return fixed `ok:false` errors
and valid node IDs without applying the call or retaining its provisional displayed prose.
Permissions,
replays, malformed provider envelopes and transport failures remain fatal, not automatically
retried.
One foreground figure and one research job per action retain their own bounded calls. HTTP limits
remain 120-second call / 45-second read / 15-second connect; API requests cap output at 4,096 tokens
(ChatGPT omits this unsupported parameter), SSE at 2 MiB, line/event/completed output at 256 KiB,
and visible text at 24,000 characters per response.

Long-session context uses the pinned upstream compaction prompt projected by
`scripts/update-compaction-prompt.py`, preserving exact current-plan structure. Before a turn, an
estimate based on reported usage plus new content (or characters/4 without usage) triggers at the
smaller of 150,000 tokens and catalog window minus 16,384 reserve. Unknown windows use 150,000.
One additional tool-free request uses the same model/effort/connection and records usage. A summary
commits atomically only after a valid nonempty completed response. Failure/cancellation preserves
the
previous summary/cut; reopening never resumes it. Full protocol/transcript, source anchors,
commitments
and graph evidence are untouched. Model input alone becomes fallible historical summary + exact
native
state/learner preferences + recent complete exchanges (up to a 20,000-token target, reduced for
small
windows). Cuts never orphan tool results or separate reasoning from its call. Encrypted/public model
reasoning is not summarized as learner evidence. Oversized uncuttable exchanges stop visibly rather
than dropping pending work. Archive safety bounds are separate: 10,000 rendered blocks, 16 million
text characters and 16 MB UTF-8 protocol. Compaction never creates teaching or graph evidence.

Hiding the runtime screen or stopping the Activity cancels the foreground job; there is no service/background-execution promise. Cancellation closes the HTTP call/body, including blocked reads. Finally checkpoints run non-cancellably on IO; streamed partial text is marked interrupted and excluded from model context. Startup marks unfinished runs/sessions interrupted; Retry starts a new charged request rather than claiming token-level resume. Legacy usage accumulates completed responses/runs. The native path also retains trustworthy reported terminal usage from rejected/incomplete responses in its parallel log; unreported spend after network loss/cancellation remains unknown. Draft writes debounce 200 ms and flush on actions/hiding. Native saved state carries no real transcript or credentials.

SQLite v4 preserves sessions, messages, questions, answers and runs, with additive migrations
from v1/v2/v3 for knowledge tables, display-title/deletion metadata and optional native-record
storage. `sessions.native_record` retains original LearnHarness JSON separately from local
checkpoints; `native_display_ids` allocates stable numeric identities for native messages/content
blocks in the same save transaction. Legacy histories remain legacy; no events are fabricated.
Native persistence/pure restoration and question/answer projections are implemented. `NativeQuestion`
reuses `RuntimeQuestion` data/submit validation but follows native normalization, deterministic shuffle,
answer-free client projection and full answer details. Pure answer/dismissal appends return a new
native archive and never trigger continuation by themselves. `NativeTeaching` now projects the
supported native probe/plan/teach subset into the shared transcript, question dock and plan page;
`NativeResponses` bridges it to the existing provider. Explicit answers are saved before a request;
opening/reopening never requests inference. Hidden commitments/reasoning stay out of pending rows,
and retry/cancellation preserve original history. The native question overflow dismissal targets
its captured call ID and saves a silent native result, without grading, revealing hidden reasoning,
or invoking a provider. Unsent drafts remain local; repeated dismissal, reopen and Retry do not
resume it. Later explicit text can continue. Native question-only batches now advance through the
same dock in authored order: intermediate answers save locally, and only the last answer wakes one
reaction request. Dismissals never wake; results stay adjacent to their calling assistant. Every call
is validated before archive mutation; mixed tools and duplicate/replayed IDs remain denied. Legacy,
practice and other callers keep single-call validation. Hidden generation summaries stay suppressed
while any graded sibling is pending, even behind an ungraded ask. Completed historical graph reads
(`list_sessions`, `list_propositions`, `find`) replay only with matching later results; they are not
teacher prose, learner evidence or newly executable tools. A private, owner-authorized desktop lesson
copy now passes offline Android restoration → authored quiz → answer → fake prose, preserving its
original history and desktop file bytes; test copies/databases were removed. Six real-parser/in-memory
SSE failure/cancellation cases preserve answers and known usage without committing partial tools.
The complete JVM suite, debug/test builds and debug lint pass. Combined API-36 native runtime/store/
migration checks report 24 passed/four explicit opt-in skips (`OK (28 tests)`); private-copy, desktop
continuation and both real process-death recovery opt-ins separately pass. Fifteen negative envelope
cases keep new graph reads, jobs and permission escalation denied. Native learner-text steering uses
an eight-message/2,000-character-per-message local checkpoint queue, not answer or tool permission
input. All queued messages append atomically to the native archive/UI before the next request at a
non-stopping response boundary. Questions, plans, practice problems, errors and Stop park them until
explicit later input/eligible Retry; compaction rejects them and opening never drains. Stale saves
preserve undelivered IDs and cannot requeue delivered IDs. Android deliberately persists undelivered
text across process death, unlike desktop's memory-only queue. Offline API-36 runtime and real-menu/
dialog tests cover delivery, capacity, cancellation, parked recovery and retained text when Send races
settlement. Broader in-run answer/dismissal and UI/tool compatibility remain unverified. Completed
provider JSON is retained separately
from its native projection; unavailable usage/cost fields are not fabricated. New sessions remain
legacy. Native `probe_done` saves its assessment/acknowledgment/handoff atomically before the
teacher request. `NativePlan` parses the pinned Mermaid authoring subset using existing bounded
DAG validation; `plan_init` stores the full tree in details and slim node IDs in model content.
Invalid maps leave the old tree intact and permit bounded repair. Initial/revised planning ends
for a natural learner reply, with no synthetic approval event; the first tagged quiz/explain call
starts teaching. `NativePractice` adds clean-ack problem ownership, hidden precommitted solutions,
write-ahead thinking markers, explicit Next, nullable conclude judgments and original-solution
reveal on the existing practice screen. Conclude permits closing prose only, never same-turn
re-pose. Silent dismissal preserves the draft and defers its synthetic conclude/ack pair until
explicit later input. Retry does not duplicate work; reopen never generates. New target IDs
validate against the whole local graph; omitted/empty targets remain untagged. Android size
bounds apply; name/coercion healing is not implemented. Unknown tools and artifacts stay blocked
without a legacy fallback. `NativeCompaction` adds native record-id cuts and usage-anchored
estimation, invalidating pre-marker anchors and retaining a 20,000-token tail. The existing foreground
command serializes a same-model/effort/connection, tool-free summary before continuation and at
successful settle; learner input is still committed before requests. Native markers and successful
summary `turns` usage commit atomically, without dropping transcript, changing question commitments
or creating prose/graph evidence. Prior summary plus newly dropped span and exact plan structure
feed the existing compaction prompt. Failed/incomplete/empty/cancelled summaries leave the old cut
intact; failed settle summaries do not append failed teachers. Reopen is local-only. Android does
not add a desktop-style background registry or compaction-divider UI.
`NativeResponses` now captures validated money before tool/output acceptance: one append-only,
idempotent native `turns` entry per foreground invocation, one step per provider call, and new
entries for retries. The final assistant/failure is its provenance; failed/cancelled summaries
use the parallel log without creating a marker/failed teacher. Reports retain disjoint cache
buckets and absent fields (unknown is not zero); known counts also reach local totals/runs.
Invalid counts are not trusted. Bounded terminal failure responses reach the runner through
`ProviderFailure` without entering error strings/logs; differing terminal-only output metadata
is retained as `reasonedTerminalOutput`, never executed as fallback. Successful compaction keeps
its atomic marker/usage save. Local `checkpoint.nativeTurn` journals each possibly in-flight call
and each validated usage receipt alongside known totals, before accepting generated content.
It is not part of the portable archive. Final native append and journal clearing commit together.
Startup recovery atomically finalizes interrupted accounting, leaves unreported steps as `{}`,
repairs local run totals/status and clears the checkpoint exactly once. Unexpected conversation
death creates a retryable native error; deliberate Stop remains `aborted`. Interrupted compaction
adds neither a marker nor a failed teacher and preserves the pending question. Reopen never pays.
Full SSE journaling, missing provider reports, full desktop/Electron UI and live-provider acceptance are not claimed.
The JVM suite and debug/test APK builds pass. The latest API-36 ordinary run has nineteen passing
checks (eleven runtime, six store, migration and legacy regression) and two opt-in process-death
harness methods skipped (`OK (21 tests)`). Store recovery covers in-flight/received/accepted/finalized
checkpoints, cache splits, idempotency and transactional rollback. Separate two-process conversation
and compaction fixtures kill the app process without `finally`; both fresh reader runs pass
`OK (1 test)`, including local-only reopen, preserved hidden commitments and explicit conversation retry.
These are accounting/process-restart tests, not task/UI restoration acceptance.
An earlier account-fixture namespace error was corrected without weakening the permission gate;
namespace guards are also JVM-tested. Six unchanged authored Android runtime snapshots pass
the pinned desktop store/readers/folds/idempotent usage append/resave (85 checks with all Android
snapshots; 83 with the original four; 79 baseline). A separate pinned real desktop handler/Agent/tool/fs
runner now passes seven authored Android → LearnHarness continuation checks (ten faux requests,
zero runtime network attempts). It covers answer/thinking write-ahead, plan repair, call-ID reminting,
practice commitment reveal/Next, existing summary projection, and explicit recovery continuation,
while retaining original transcript/turn prefixes and opaque fields. Data/home/credentials are
isolated; runtime networking is denied. This is not Electron/UI, live-provider, reverse Android
continuation, graph/artifact execution or export/import acceptance; the upstream test gate skips
automatic extraction/compaction. A separate opt-in API-36 test now restores and continues all six
post-settlement desktop records through the existing Android native runtime (`OK (1 test)`).
It preserves complete message/usage prefixes, opaque fields and hidden commitments, commits new
answers/thinking before fake inference, and verifies exact practice reveal, compaction projection
and local reopen without new requests. The ordinary native runtime class passes eleven tests and
skips three opt-in methods (`OK (14 tests)`). Test-local model/connection and zero-based local
counters are explicit; this is not production import or historical-counter reconstruction.
No production runtime change was needed. This bounded authored Android → LearnHarness → Android
cycle is not UI, live-provider, graph/artifact or transfer-installation acceptance. See stage 2 in
[the interoperability plan](docs/LEARNHARNESS_SYNC.md).
A separate pinned Next/Chromium smoke runner (`scripts/check-learnharness-ui.mjs`) now passes
five UI checks with six faux requests and no real provider calls against those desktop records.
It covers quiz reveal/confidence/both thinking channels, practice reveal/Next/silent discard,
compaction history/dividers and explicit failed-turn Retry, retaining native history/usage prefixes.
The real pages/routes/tools/stores stay intact; only the chat handler's existing engine factory
is injected. Source/assets and dependency metadata are pinned; data/home/auth/browser profile
are disposable. Next's npm update poll is blocked; dictation's expected no-key 503 is outside scope.
Six authored screenshots and a result report are local ignored evidence. The server/browser closed
and their processes/ports were checked absent. This is not Electron shell, live-provider,
graph/artifact or transfer-installation acceptance; stage 2 remains incomplete.

Drawer long-press
opens a native context menu; rename input and delete confirmation use native dialogs. Renaming
changes presentation in the drawer, graph groups,
source links and graph metadata reads, never the original learning goal or wire transcript.
Confirmed deletion stops that chat's foreground work and transactionally clears its checkpoint,
messages, questions, answers, runs and graph source/coverage/run records. Propositions and reasoning
chains remain; a non-openable origin row retains only its ID, group title, timestamp and deletion
marker. Deleted chats are excluded from navigation/recovery, and stale saves cannot resurrect them.
The graph keeps named groups without inventing source links; details disclose unavailable sources.
Build/lint and test-APK compilation plus host SQLite DDL/migration/deletion checks pass; native
management/cancellation fixtures are compiled but have not run as a full suite; only the focused
v2 migration regression noted above was device-executed in this work.
Checkpoints preserve model/prompt version, phase, wire history, pending tool, provisional route and
input state. Accepted answers and their source message IDs commit transactionally with the
checkpoint; `(session, call_id)` prevents duplicate answers. Replacing session or message rows is
deliberately avoided so foreign-key cascades cannot erase evidence; checkpoint message writes
UPDATE/INSERT only changed rows, retaining knowledge source anchors. Only a retracted provisional
tail beyond the authoritative last row is removed. Large checkpoints are read through bounded SQLite
substr slices so multi-megabyte Unicode history does not exceed Android CursorWindow row limits.
IO/storage failures are surfaced; no destructive migration or fabricated recovery is used.

Use coroutines, structured concurrency and Flow. A bounded multi-step loop yields model deltas, validated tool calls, results, usage and completion/errors. Provider and local tool outputs are untrusted inputs: enforce schemas, byte/token limits, allowed tools, timeouts and step budgets. Cancellation closes streaming responses and cancels child work; never convert cancellation into a successful answer.

- Prober/Teacher own teaching; Extractor/Auditor now run in the separate foreground knowledge channel. Practice, Researcher, PDF Reader, Visual Maker and Demo Builder remain later scoped roles, not an always-running multi-agent swarm.
- Context selection is deterministic and budgeted: relevant session evidence, selected graph facts and role-allowed instructions/tools. Context management must retain references to source records.
- Preserve original instruction/skill sources under `assets/learnharness/`, with source revision, AGPL license and SHA-256 checks; keep Android compatibility text separate and load only active role instructions. A user-editable local instruction file is data, not permission to bypass application security/tool policy. Keep prompt versions attached to runs.
- A session execution scope has an explicit owner and shutdown. Fragments collect while started and release view collections when stopped/destroyed; native AppKit fragments are not AndroidX lifecycle-aware by assumption. Do not introduce `GlobalScope`, capture dead Views in long jobs, or promise uninterrupted background execution.
- Persist recoverable checkpoints before acknowledging durable changes. MVP execution may require foreground use; after interruption show interrupted/retry state, not invented completion. Background recovery is a later explicit feature.

## Connectivity and storage: phase 4 implemented, extensions deferred

BYOK uses Android Keystore AES-256-GCM with a fresh provider-generated IV and atomic ciphertext replacement in `noBackupFilesDir`. Key entry disables view-state/autofill saving and the entire Providers & models window is FLAG_SECURE; leaving clears the field. Keys are read only for the Authorization header, never inserted into model input, database checkpoints, logs or exports. Forget key removes both ciphertext and alias; missing/invalid Keystore keys require explicit reset/re-entry, never plaintext fallback. Model ID/settings are separate. Session content is private SQLite, not encrypted-at-rest beyond Android's storage protections. `store=false` is requested, not represented as a provider zero-retention guarantee. API billing and data transfer are disclosed before generating.

Knowledge/evidence and dependency plans are implemented in phase 5. Documents/artifacts and
jobs/practice tables remain later features. Context compaction is implemented as described above.
Additional providers, remaining specialized rich content, and background recovery remain deferred.
Full release dependency/security review, API-26/device diversity and a real-key smoke test are not
claimed by the deterministic emulator checks.

Selected-lesson interoperability with LearnHarness is planned, not implemented. The pinned
compatibility baseline, runtime differences, related-subgraph scope and manual conflict rules are
recorded in [docs/LEARNHARNESS_SYNC.md](docs/LEARNHARNESS_SYNC.md). Direct synchronization of the
live SQLite database and desktop JSON/JSONL stores is not part of that plan. Stage 1's
[frozen native contract and offline reference checks](docs/LEARNHARNESS_NATIVE_CONTRACT.md)
are available. Native persistence/restoration, question/answer foundations and a gated teaching
UI/provider path are implemented; full native runtime adaptation and transfer remain unfinished.
The agreed direction is to extend this Kotlin native-contract executor, not embed the desktop engine
or maintain two independent teaching logics indefinitely. First ship bounded native transfer with
explicit capability/dependency blockers; after its gates pass, make the native path primary for new
lessons. Existing lessons keep legacy execution until a separate explicit migration is validated.
Android lifecycle, storage, UI and billing/permission boundaries remain authoritative on the device.
`NativeGraphSelection` now provides pure provenance-based native assertion selection, preserving first
definitions, canonical chain identity, required endpoints and raw unknown fields without incident-
chain expansion. Four JVM tests and a shared pinned-native fold vector pass (87 reference checks with
six saved Android snapshots). `NativeTransferPackage` now wraps selected original native records and
that subgraph in a bounded ZIP with `manifest.json`, sizes and SHA-256; its stream reader checks
member integrity/identities and recomputes a partial dependency/projection report. The manifest is
platform-neutral (`learnharness-transfer` v1, native chat schema v2, native graph schema v1), not a
pinned-commit permission. Transfer requires explicit chat v2 and refuses v1, unstamped and future
records without migration. Local legacy v1 records remain readable without changing their bytes on
open; native mutations now stamp v2. Image snapshots, side conversations and opaque message metadata
remain in original JSON, not a promise of plugin/UI support. Existing projection/dependency blockers
still apply. Frozen v1 fold fixtures remain reference-only and byte-preserved.
Package and graph-selection JVM checks include an explicit synthetic
real-desktop-producer → Android reader/re-export → real-desktop-reader/graph-fold cycle. Native
payloads remain inert, source paths are not resolved, and sender claims never authorize continuation.
The desktop fork has general Markdown/TXT/native JSON and ZIP export. Both transfer screens now
use Import/Export buttons with short warnings, without separate preview actions or acknowledgement
checkboxes. Import accepts a source-free ZIP or one original lesson JSON without a graph; checks
run automatically, pausing only for errors or explicit local/incoming conflict choices. Android
rechecks revision and installs atomically in SQLite (currently v6). Alternate native records and displaced local
checkpoints remain internal for conflict safety; there is no saved-version export or raw graph
inspector in the UI. Deleting an Android lesson also erases its saved versions. Original native graph
ledgers/format metadata remain stored independently; this is not integration with the Home graph.
Imported lessons continue with locally configured model/connection settings, never foreign account
or model overrides. Android binds an initially unbound `imported` connection locally; opening remains
request-free. Continue, learner text, answers and the existing practice actions explicitly start work.
Missing/invalid settings use the provider setup flow instead of silently choosing an account. Source/attachment members,
unsupported projections, known missing dependencies, ambiguous shared graph definitions, deleted-ID
restoration and replacement of existing graph evidence remain blocked. Imported native graph citations
also block changing/removing their source messages, while append-only continuation preserves those
citations and remains transferable. Pending-steer reads use the same sliced checkpoint reader as
restoration, including checkpoints larger than Android's database row buffer. The transfer screen also
exports 1–100 selected active native records to ZIP through the Android create-document picker, without an
extra preview dialog. Capture shares the runtime writer gate and a SQLite snapshot; unsettled,
unexportable or deleted selections are refused. Native graph assertions are provenance-selected, including
required endpoint definitions but excluding unrelated transcripts/assertions. Original contributing
format metadata is preserved; differing opaque format files block a combined export rather than
being merged or discarded. With no selected assertions, only an unambiguous global format is used.
ZIP excludes Android checkpoints, coverage, local title overrides/drafts, account bindings and saved
alternate versions. File export itself needs no extra schema change.
An opt-in synthetic instrumentation check installs a desktop ZIP in disposable SQLite, exports via
`SessionRuntime`, then verifies original payload bytes through the desktop readers/fold. The actual
Android selection/preview/save-document path was also checked with the authored sample. These are
not by themselves desktop receiver installation or full two-app acceptance. The desktop fork now
also has source-free native ZIP/JSON validation, explicit conflicts, version retention, journaled
installation and an explicit-input pause: imported history never auto-continues on mount/sync, and
background jobs/extraction remain paused until accepted learner input. A later synthetic cycle exercised
both installers and a return to Android with unchanged payloads and no provider requests. Offline
continuation checks now pass for ZIP/JSON imports in Android and the desktop real handler/agent/store,
using local models without adopting foreign overrides. Sixteen focused API-36 transfer/runtime checks
passed (one separate synthetic bridge skipped); eleven package/graph JVM checks passed (one bridge
skipped). Desktop continuation/transfer/session/export/compaction selection: 136 passed. Debug/test
assembly, debug lint, desktop TypeScript and scoped ESLint passed. No live providers were called.
Desktop browser/Electron, the full manual conflict workflow, broader runtime compatibility and sources
remain gates. See
`docs/LEARNHARNESS_SYNC.md` for evidence, format, bounds and exclusions.

Experimental LAN exchange extends these same screens, without replacing file Import/Export.
**Connect a device** enables the listener and QR in one click with automatic address selection;
saved devices show names and green/red status dots, without IP/port/path details or manual Refresh.
`ReasonedApplication` owns the shared `LessonLan` foreground heartbeat: any started activity keeps it
running once per second; minimizing stops it. Three missed replies mark the peer offline; desktop
presence expires after three seconds without an authenticated request. QR scanning is portrait.
LearnHarness exposes a separate, explicitly enabled HTTPS transfer listener, not its generic UI/API.
QR pairing carries a five-minute single-use key and the exact TLS certificate fingerprint; Android uses
ZXing scanning and a dedicated pinned OkHttp client, with manual connection input as a fallback.
Only private IPv4 addresses are supported; proxies/redirects and public-web/provider trust reuse are
forbidden. Requests to the same host, port and certificate fingerprint reuse a pinned client. A changed
peer gets a fresh TLS factory while sharing only this LAN client's dispatcher/pool; Forget cancels LAN
calls and releases those resources. Credentials stay in Android Keystore-backed storage and the
desktop's private identity file.
The phone initiates selected-lesson send/receive, using the existing ZIP preview/conflict/install gates.
SQLite v6 adds atomic operation receipts; desktop receipts share its rollback journal. Pending Android
ZIPs are app-private and operation credentials encrypted, enabling explicit Retry/Discard after loss of
connection or process. Import/open still starts no model work; differing versions still need choices,
not automatic baseline-based merging. Thirty focused desktop checks, fourteen Android transfer checks
and a separate opt-in real HTTPS emulator round trip (including heartbeat/stop) passed without
provider/public fetches. Camera,
physical Wi-Fi/firewall and browser/Electron UI acceptance remain unverified.

### Optional ChatGPT plan connection

The owner selected a public open-source distribution. `ChatGptAuth` follows the documented OSS public-client flow: stable per-install UUID host ID, dynamic first registration, retained per-registration client ID/verified subject, browser authorization, fresh state/nonce/S256 PKCE and an ephemeral 127.0.0.1 `/auth/callback` listener. Callback parsing is bounded and checks state, duplicate parameters, host and returning client ID. Nimbus JOSE+JWT 10.10 verifies RS256 signatures using the pinned issuer's JWKS, issuer/audience/expiry/nonce/authorized party and optional access-token hash; no hand-written signature verification. Identity-only grants stay signed in but cannot generate through the plan.

Accounts, access/refresh/ID tokens, scopes, expiry and host ID share an atomically encrypted no-backup record separate from BYOK (maximum ten registrations/256 KiB). Refresh and account writes serialize through one mutex; rotating credentials persist before inference. Terminal refresh errors clear tokens but retain registration/identity for reauthorization; temporary errors do not erase credentials. Sign-out stops generation, attempts remote refresh-token revocation and clears local tokens, reporting unconfirmed revocation with a ChatGPT settings link. Explicit reset recovers unreadable credentials but discards registrations/host and does not revoke remote grants; an inline summary explains the recovery purpose and the retained lessons/remote access before its existing confirmation dialog. Visible account labels use verified email without opaque registration suffixes; internal connection IDs and billing isolation are unchanged. OAuth/discovery JSON stays bounded at 256 KiB; only the model catalog gets a 2 MiB allowance, checked before reading the complete body. Oversized responses have a local safety-limit explanation, not a plan-quota message.

Each saved session fixes its connection to `api` or one issued registration; old checkpoints default to `api`. Switching the provider settings picker never changes a session's billing, and plan failures never fall back to an API key. Requests use the same public Responses HTTPS/SSE adapter, `store=false`, `stream=true` and complete input history. Plan requests use a Kotlin port of upstream `chatGPTPayload`: selected model, `store=false`, `stream=true`, its optional-field allowlist, system→developer history conversion, and top-level `tools` under the `learnharness` namespace. The old `additional_tools` input substitution is removed. Unsupported parameters (including `max_output_tokens`) are stripped. Native validation accepts that namespace only for plan sessions, rejects foreign namespaces, and retains legacy unnamespaced calls. Original call IDs/item IDs, namespaces and opaque reasoning persist with their tool results. Stream errors honor top-level and nested machine codes; any response error, premature `[DONE]`, EOF or missing completed terminal fails without committing tools. API-key payloads remain unchanged. No hosted tools, cookies, ChatGPT conversation access, client secret or undocumented inference endpoint is involved. Provider settings and plan sessions expose Manage usage and explicit plan/credit disclosures.

Sign-in is app-owned so it can continue while the system browser covers the activity; no foreground service is added. Cancellation/timeout closes the loopback socket. If Android kills the process during authorization, pending PKCE/state are intentionally lost and the user starts a fresh attempt; an already-issued registration is retained once received. Live catalog loading and explicit refresh were verified on the owner's already-authorized Pixel 8 Pro, with seven model choices. One explicitly authorized Pixel 8 Pro diagnostic later received HTTP 200 with 76 valid JSON SSE frames under an unexpected Content-Type label; the old header gate stopped it before parsing. That gate is replaced by strict framing/completion checks, verified with fixtures; no second live request was sent, and end-to-end lesson completion is still unverified. Fresh Android browser authorization and production refresh-token rotation remain unverified; deterministic local fixtures are not an eligibility guarantee. API-key use stays independent.

## Provider seam

Every request starts as one canonical, Responses-shaped JSON object from `canonicalRequest` in
`controllers/SessionRequests.kt`. It carries the model, instructions, input items, tool
declarations, an optional reasoning effort and `max_output_tokens`. No vendor field appears in it.

A custom endpoint is a `key:custom-<endpoint>` connection whose endpoint is a short SHA-256
fingerprint of the normalized URL. The URL, keyless flag and encrypted credential are scoped to
that fingerprint, so editing the saved URL creates a separate endpoint instead of redirecting an
existing session or reusing its key. The first custom-endpoint build stored one shared URL and key;
startup pins that legacy endpoint once, and sessions that still hold `key:custom` keep using it.
Chat-compatible base URLs are used verbatim: only `/models` or `/chat/completions` is appended,
never an inferred `/v1` segment. Mistral and Vercel AI Gateway therefore carry `/v1` in their
provider base URLs. Custom endpoint keys accept 1–512 printable ASCII characters; saving an empty
key field removes the key. Registry-provider and Brave key entry retain their 16-character minimum. The generic
encrypted store accepts nonempty values up to its configured byte limit, not a provider-specific minimum.
`max_output_tokens` stays out of ChatGPT-plan requests; the plan payload allowlist strips it even
when a shared caller supplies it.

Every API-key request carries `User-Agent: Reasoned/<version> (Android)`. The registry asset can also
carry provider-level headers and one session header. OpenCode Zen and OpenCode Go send
`x-opencode-client` and the stable `RuntimeSession.id` in `x-opencode-session`; NVIDIA sends its
poll and billing-origin headers. The transport owns the credential and the SSE `Accept` after the
provider headers are applied, so provider data cannot replace either. Model-list requests omit the
session header. Imported lesson ids are bounded visible ASCII at parse time, and the transport skips
an unsafe id rather than passing it to OkHttp.

The Chat, Anthropic and Gemini wires translate a `input_image` data URL into their native inline
image shape. Gemini function calls keep their `thoughtSignature` in the archived tool call and
replay it only for the same provider, API and model. The Responses path already accepted the same
image item.

`api/Providers.kt` loads `assets/providers.json` and maps each provider to one of four wires,
`RESPONSES`, `CHAT`, `ANTHROPIC` or `GEMINI`. For the API-key providers,
`api/ProviderTransport.kt` owns the single OkHttp call, the base URL, the auth header and the HTTP
error mapping. It hands the canonical object to `ChatWire`, `AnthropicWire` or `GeminiWire` for
translation, or applies the small Responses adjustments in the same file. Callers above
`ModelProvider` never see a vendor format.

Each wire parses its stream into `WireResponse`, the shared accumulator that returns the same
Responses-shaped envelope the OpenAI path produces. `NativeResponses` projects that envelope into
the archived assistant message, so session, tool and compaction code read one shape for every
provider. Unknown vendor fields stay in `reasonedResponses`, and missing usage is never invented.
Anthropic thinking blocks retain their individual raw `thinkingSignature` proofs and `redacted`
flags, matching LearnHarness/pi-ai. Legacy Android Responses-JSON signatures remain readable;
replay still requires the same provider, API and model. Aggregate reasoning/signature limits remain
24,000/65,536 characters even across multiple blocks. Tool IDs may arrive after argument fragments;
only a conflicting supplied ID is rejected, and a missing ID gets a stable fallback at completion.
JSON-null Chat tool fragments are absent values, not the literal text `null`.

Per-model differences live in the asset as compatibility flags. The wire code branches on those
flags, not on provider names. The examples are `thinkingFormat` and `thinkingMap` for the Chat wire,
`adaptive` and `effort` for Anthropic, and `thinkingParam` for Gemini.

`ProviderWireTest` passes 24 tests covering the wires, inline images, native Anthropic/Gemini
signatures, legacy archives, aggregate limits, the registry and connection ids.
`ProviderEndpointTest` passes four tests that drive the real transport for all 33 providers against
a mock HTTP client, including exact URLs and provider/session headers. `ProviderKeylessTest` passes
six tests, including verbatim custom model/generation URLs. The full JVM suite reports 87 tests:
84 passed, two skipped and one pre-existing Windows-only CRLF failure in `NativeTransferPackageTest`,
reproduced on the base commit; CI runs on Ubuntu.
On 2026-11-04, debug/app-test assembly and debug lint passed; the focused offline API-36 ChatGPT
fixture passed with account addition, account switching and provider selection during sign-in.
A synthetic two-way check against pi-ai 1.4.0, as used by LearnHarness reference `958328c`, preserved
separate Anthropic signatures and redacted blocks through native replay with all HTTP mocked.
On 2026-11-06, the app's exact request shape was sent once to each of the 33 live endpoints with a
fake key. All reached an auth or model gate after fixing OpenCode Go's missing session header and the
Mistral and Vercel base paths. No successful model request was made. Account eligibility, model
availability, tool-calling quality and live image acceptance remain unverified.

## Graph: phase 3 implemented

`SampleGraph` supplies 30 stable-ID propositions, 32 illustrative directed relationships and six
named clusters. Text lives in resources. These are not extracted facts, assessed mastery or a
session plan. Summary screens show the name and brief statement with no invented source-chat links.
Relevant sample-lesson navigation remains in the toolbar menu. No source citation, confidence or
learning history is fabricated.

`HomeFragment` computes a deterministic cluster layout on `Dispatchers.Default` while shown, cancels view work when hidden/destroyed, and binds a separate read-only `GraphSnapshot` on the main thread. Layout is not simulated inside drawing. `KnowledgeGraphView` caches paints, radial region shaders, shortened labels and reusable collision rectangles. It draws light dots/fine lines/soft semantic regions, hides overlapping labels, and invalidates only on layout/data, camera, selection or search changes and finite native selection fades. Node and cluster text scale proportionally with relative fit zoom. Selection fades respect disabled system animations and finish/cancel when hidden/detached; there is no physics timer, animation coroutine or idle redraw loop.

A single `GraphCamera` handles fit, pan, inverse picking and clamped focus-preserving zoom. Platform `GestureDetector`/`ScaleGestureDetector` handle taps, dragging, double-tap and two-pointer scaling; moving the pinch centroid pans the camera. Picking uses the nearest node within a 24-dp screen radius; dense areas remain ambiguous until zoomed or browsed. Native toolbar-overflow zoom/Fit actions provide non-pinch controls; sample lesson and style-reference navigation also live there instead of bottom button rows. The view parcels only camera center, relative fit zoom and selected ID. Resizing preserves relative zoom/world center; the fixture is regenerated, not serialized into saved state.

A Home search button opens `GraphSearchFragment`: native `EditText`, `ListView` and `ArrayAdapter` provide case-insensitive word-prefix search over labels/statements, explicit no-match feedback and all 30 nodes when the query is empty. The search bar expands into the screen (700 ms) and collapses on return (300 ms), with a search/back icon crossfade; system animation settings apply. Query/selection survive recreation, and result focusing waits until a restored hidden graph has laid out. Choosing a result focuses/selects the node; a small native tooltip above it, with a chevron and a 48-dp touch target, opens its readable ScrollView details. The tooltip tracks camera changes, stays within the viewport, hides for offscreen nodes and fades between selections. Search rows wrap full propositions. The visual Canvas is omitted from accessibility focus in favor of this complete native search/browse/detail route; virtual Canvas nodes and a full TalkBack journey remain future validation/work, not claimed capabilities.

The fixture deliberately uses a fixed six-cluster arrangement, radial tints, linear picking and O(n²) label decluttering. Large real graphs need bounded incremental layout, spatial indexing and an appropriate accessible representation. Saved camera/selection are presentation state, never knowledge evidence. See DESIGN_SYSTEM for the visual comparison and IMPLEMENTATION_PLAN for checks/limitations.

## Rich content: phases 6, 8

Phase 6 Mermaid/SVG slice is implemented. Local PDF/text attachments are described below.
Native Markwon document spans now recognize `mermaid` and `svg` fences. `DiagramPlugin` displays
tappable static images with descriptive labels, a shared bounded 24 MiB bitmap/source-key cache and
attachment-aware cancellation. Inline and fullscreen views use the same 2048px-long-edge bitmap;
tapping retains the visible bitmap even if it was evicted, so opening a ready preview does not
repeat rendering. Cache misses after restoration still rerender locally. Image-only touch handling
bypasses TextView selection/focus-induced scroll, while ordinary prose selection and
keyboard/TalkBack spans remain native. Equal transcript rows no longer report a spurious adapter
change/re-follow. Ordinary code blocks and LaTeX retain their native rendering. `DiagramFragment` is
a native fullscreen bitmap canvas with pinch/pan, double-tap/toolbar fit, labeled accessibility zoom
actions; raw source is not exposed in the UI. Reopening does not call a model.

`DiagramRenderer` serializes all local jobs through one short-lived WebView at a time. The
unmodified Mermaid 11.17.0 browser bundle is pinned/hash-recorded locally, using strict security,
dark theme, 16px sans-serif and plain SVG labels. Source is at most 24,000 characters/64 KiB;
configuration directives/frontmatter are denied, graph edges capped at 200. The app-owned runner
rasterizes within 15 seconds: UI previews request a 2048px long edge (at most 2048×2048), including
upsampling small vector sources before rasterization. Visual Maker keeps the original
natural-size/1024px cap and 512 KiB PNG transmission bound, so UI sharpness does not increase model
image size. Native PNG result limits remain bounded by the selected profile. Authored SVG is
XML-validated (namespace, allowed elements, finite bounded viewBox, depth/count, no active
tags/events/references/external styles), then decoded as an inert SVG image, never inserted into the
live document. CSP, request interception and WebView flags independently deny network, file/content
URLs, frames, workers, storage and privileged bridges. Only the bundled script and app-owned runner
execute. Malformed/unsupported output keeps source available and fails visibly in the inspector;
this is not an HTML/JS demo sandbox. Owner-requested `ReasonedDiagrams` diagnostics report ephemeral
render IDs, elapsed time, source character count, WebView version, fixed stage/error categories,
resource status, console severity/line and PNG dimensions/size. They never log source, lesson text,
URLs, console/error messages or stacks. Owner-device logs identified the Mermaid bootstrap failure:
the deny-all interceptor returned HTTP 403 for the renderer's main frame, leaving both engine and
runner absent until timeout. The renderer now loads an exact intercepted local HTML route plus the
pinned script route; only the runner's inert SVG data-image decode may use browser handling. All
other requests remain blocked and network/file/content denial stays enabled. Main-page/engine
loading errors fail immediately. This correction is build-checked, not yet device-render verified.

The teacher's `visual` tool is available only after an approved plan. `VisualMaker` projects the
pinned upstream INSTRUCTIONS verbatim, adds an independent Android capability note, and ports
write_svg/edit_svg/render_svg → actual PNG → selected-model inspection/revision → final-notes
semantics. At most eight stage calls, 18,000 SVG characters, 512 KiB PNG and 2 MiB stage history; no
final delivery unless the current source's actual image reached a completed model request. The
source plus final notes persist as a typed FIGURE transcript row: MODEL-REVIEWED, not independently
verified. Plain inline SVG/Mermaid has no review badge. Stage images/protocol are temporary;
previews rerender offline from saved source. Figure rows are not canonical graph evidence. A durable
interrupted tool result precedes work, completed stage usage is checkpointed, and
cancellation/restoration never resumes generation silently. Same session model, effort, connection
and billing, with no automatic vision-model fallback. Figures send only their self-contained brief
and local renders, not the full lesson. Usage totals include completed figure calls; the context
ring remains the last teaching-request snapshot. Device rendering, gesture/accessibility and live
vision acceptance remain unverified.

- Formulas/Markdown: native Markwon/math spans, not a whole-screen WebView; genuinely wide math
  retains horizontal overflow.
- Mermaid: offline specialized rasterizer only; no interactive bindings or generated-JS execution.
- Attachments: `LessonDocuments` copies SAF file/tree selections into private, session-owned snapshots
  (32 files, 25 MiB/file, 64 MiB/session; UTF-8 text up to 2 MiB). Tree traversal is bounded and skips
  unsupported files. The file picker filters PDF, `text/*` and Android MIME mappings for the supported
  text extensions; folder selection has no MIME filter. Import still validates the actual content.
  A failed/cancelled import rolls back that batch. Unsubmitted drafts use private
  cache; committing a lesson/source change promotes its snapshot to durable private files. Checkpoints store opaque IDs,
  display names, sizes and PDF page counts, not provider URIs or persistent grants. Explicit source
  removal/deleting a lesson deletes copies after the checkpoint/database change; old read history remains.
- PDF: platform `PdfRenderer` previews one bounded 2048px page using the existing zoom/pan canvas.
  PDFBox-Android 2.0.27.0 (Apache-2.0) extracts selected-page text on API 26+, with bounded scratch
  storage and output. `read_attachment` validates session-owned IDs, 1-based PDF page/0 for text,
  chunk offsets and image mode. Text chunks are at most 12,000 characters; page images are bounded
  1536px JPEGs (at most 700,000 JPEG bytes). Native image results reserve 1 MiB below the
  16,000,000-byte archive ceiling for a response/failure receipt and final usage accounting;
  a result that exceeds this budget becomes an `attachment_limit` tool error without an image,
  preserving earlier history. Scans require image reading, not local OCR. Source results carry
  filename/page citations and untrusted-data labels; native tool images project to model input,
  never learner evidence.
  Nothing is read by a model on selection or preview. Source reads share the explicit foreground
  turn, model, connection and limits; unsupported vision fails without model/billing fallback.
  Full local source files are not included in the experimental lesson transfer format.
  Offline checks: 17 focused JVM tests and three API-36 instrumentation tests passed, covering
  authored file/tree snapshots, PDF/text reading, preview/restoration/removal and native fake-provider
  continuation without automatic requests. Manual system-picker and authenticated vision acceptance
  remain unverified.
- SVG: source/notes/model-review status are persisted; bitmap previews are bounded ephemeral caches.
  Model review is never presented as an objective correctness guarantee.
- Generated HTML/JS: **disabled until isolation is demonstrated**. No privileged `addJavascriptInterface`, credentials, app file access or unrestricted networking. WebView flags alone are not proof of an adequate sandbox; build a threat model and malicious fixtures before enabling execution. Respect the specification's fail-closed requirement.
- Research/PDF/web text is untrusted evidence, never a new instruction authority. Preserve citations and tool permissions independently of retrieved content.

## Validation and independence

Kotlin instrumentation checks the shell, mock classroom and graph: navigation, font roles, drafts/choices/confidence, parcelled partial-stream recovery, stable IDs/payloads, retry limits, reading position, real keyboard geometry, deterministic graph layout, camera/inverse-picking math, actual native pan/pinch events, parcelled camera/selection, search/browse and detail navigation. Screenshot generation was removed at the owner's request; older capture links in DESIGN_SYSTEM are historical. These historical checks do not imply a secure demo runtime. Attachment checks use authored local
PDF/text sources and fake providers; live model image acceptance is separate.

Later milestones add fake-provider/domain tests, persistent graph integrity, parsing and security fixtures at the point their code exists. Real-model smoke tests remain opt-in and separate. Measure scrolling/layout/rendering before performance abstractions; use Profiler/Perfetto when warranted.

LearnHarness instruction/skill sources are now imported verbatim under `assets/learnharness/` at the owner's request, including inactive specialist/compaction source references. Their AGPL terms and corresponding-source obligations apply; this is no longer reference-only use. Reference licenses, font notices and the distinction between architectural inspiration and code reuse are recorded in REFERENCES. Choose a first-party distribution license and complete the release notice/security audit before publishing.
