# Reasoned design system

Reasoned is a dark, native Android reading and learning environment. Its visual direction is
**Academic Minimalism**: the subject of the lesson has the strongest voice. Navigation and tools
should be easy to find, but quieter than the material. The knowledge map represents relationships,
not grades.

The original idea, teaching approach and visual starting point come from Amos Blomqvist’s
[LearnHarness](https://github.com/amosblomqvist/learnharness). Android navigation and engineering
follow the Mastodon/AppKit approach. See [REFERENCES.md](REFERENCES.md) for sources, licenses and
attribution, including the graph search transition. Historical captures and upstream CSS are
references, not acceptance criteria. The current native resources and binding code define the UI.

## Foundation

`app/src/main/res/values/{colors,dimens,styles,themes,dialog_styles}.xml` own the shared tokens.
Use them for dynamically bound controls as well as layouts.

| Role | Token | Value |
| --- | --- | --- |
| Page, reading canvas, primary action ink | `background` | `#141414` |
| Functional group, dock, sheet | `surface` | `#1C1C1C` |
| Raised surface, answer, segment track | `accent_surface` | `#242424` |
| Reasoning field and numbered markers | `interactive_surface` | `#2A2A2A` |
| Selected answer or segment, unchecked switch track | `selected_surface` | `#383838` |
| Decorative rule or table grid | `border` | `#303030` |
| Interactive outline, checked switch track | `outline` | `#808080` |
| Main ink, focused input stroke, primary fill | `foreground` | `#E6E6E6` |
| Supporting text and neutral indicators | `muted_foreground` | `#A0A0A0` |
| Correct / positive state | `answer_correct` | `#75C99A` |
| Incorrect / error state | `answer_incorrect` | `#E5A0A0` |

Use a 1 dp input outline and a 2 dp focus stroke. A decorative rule is not a focus indicator.
Keep reported confidence neutral in results. The active slider's colors indicate only the current
self-reported level. Never infer success from confidence, a visited plan step or the number of
graph edges. Cluster tints group related material; they are not app accents. The existing transcript
edge fade and graph regions serve reading and grouping, not chrome decoration.

### Type

| Role | Face | Size |
| --- | --- | --- |
| Lesson title, editorial prompt or concept title | CMU Serif Bold | 28–32 sp |
| Toolbar, section or dialog title | Source Sans 3 Regular | 20 sp |
| Reading, input, navigation and choices | Source Sans 3 Regular | 16 sp |
| Primary and secondary buttons | Source Sans 3 Regular | 15 sp |
| Form labels and disclosures | Source Sans 3 Regular | 14 sp |
| Supporting metadata | Source Sans 3 Regular | 13 sp |
| Inline and block code | JetBrains Mono | 14 sp |

Bundled Source Sans cuts are static 400, 700 and 900. Do not synthesize intermediate weights.
Use regular for controls; reserve bold for current steps, emphasis and educational structure.
`TextAppearance.Harness` defaults to `@font/prose` (Source Sans 3). `@font/title` is CMU Serif.
The historically named `@font/ui` is **JetBrains Mono**, reserved for code, not interface copy.
Do not set a global `android:fontFamily`: platform TextViews can then override individual text
appearances. Apply the default through `Widget.Harness.TextView`; set widget-specific font roles
where platform styles supply their own family.

Reading rows use `reading_leading` (1.1 times native font metrics); shared editors use 1.1.
Keep normal Android scaling and fallback fonts. Allow titles, descriptions and primary actions
to wrap. Truncate only bounded previews and secondary identifiers with an accessible full value.

### Geometry and interaction

- Use 4 dp between a title and detail, 8 dp between a label and its control, 8–12 dp within
  groups and 16–32 dp between sections. Standard pages including Settings use 16 dp gutters.
  The transcript is full width; reading rows own their 24 dp gutters. Avoid stacking insets.
- Functional panels use 12–16 dp padding. Supporting icons are 20 dp, chevrons 16 dp and
  standard actions 20–24 dp. Layout icons with their labels, not at the edges of centered buttons.
- Controls use 8 dp corners, functional groups 12 dp and prominent editors/docks 16 dp. Dialogs
  and AppKit sheets retain 28 dp corners. Never add a panel just to outline another panel.
- Preserve at least **48 dp** targets, including icon actions, options and disclosures. Use native
  ripples, keyboard focus, checked state, accessible names and live-region feedback. Disabled
  actions dim; the graph tooltip owns its own fade instead of applying the button animator.
- Use AppKit’s toolbar and fragment stack, inset ownership, predictive back and standard navigation
  transitions. On first open, the new-session form fades in and moves up 8 dp. Short local
  transitions respect disabled animators. No idle animation loop.

## Shared controls

`Widget.Harness.Button` is the high-contrast primary action. `.Secondary` is a quieter filled
alternative. `.Composer` is a compact borderless text action; `IconButton` and `Button.Icon`
provide circular feedback. Keep send and stop in the same position with the current action’s name.

`Widget.Harness.Navigation` provides full-width native action rows with optional start drawables.
`.Navigation.Preference` adds an RTL-aware end chevron. `rowLabel` keeps the title and optional
supporting text or current value together as one accessible action. Use actual compound buttons
for checkable settings, not a clickable container nested around a switch. For short mutually
exclusive groups, `.Segments` and `.RadioRow.Segment` keep native RadioGroup behavior: a shared
12 dp track, 4 dp inset, neutral selected fill, muted inactive text and distinct keyboard focus.
The research switch uses a white thumb when on and a muted thumb on a darker track when off.
Keep the native thumb position and checked semantics.
Long lists use checked text rows with trailing native indicators.

`ChoiceBottomSheet` uses a toolbar, local search for eight or more choices, a scrolling LiteX
list, an empty state and a separate Cancel/OK footer. Search matches names and included identifiers
without changing the original selection indices. A filtered-out choice cannot be confirmed until
visible again. Only OK commits; backing out, swiping or cancelling does not change the connection.
Model sheets show Refresh in the toolbar beside the overflow menu for manual ID entry. Opening
uses local data. Refresh keeps the sheet and vertically centered search field in place, preserves
the pending choice by model ID when available, and shows failures inline. The provider list keeps plan and
custom endpoint entries near the top, then providers with saved keys before the remaining catalog.
A saved key is not a successful connection test. Do not fetch logos or credentials for decoration.

## Learning surfaces

- **New session:** lead with the learning or practice goal, then the attached context, mode and
  applicable question format or practice targets. Keep the web-sharing notice and the destination
  and cost disclosure before Start. Web research is an explicit per-session switch. Until a
  provider and model are configured, Set up connection is the only primary action. Check the
  selected plan account, saved key or explicitly keyless endpoint locally, not network reachability.
  Once configured, show the provider and model row and require a nonblank goal to enable Start.
  The whole form scrolls with the keyboard; opening settings must not submit or erase the goal.
- **Document:** keep teacher prose on the page. A subdued learner band and a transition rule
  distinguish turns without chat bubbles. Clarify acts on the passage or selected text. The
  side conversation uses a leading rule for the quotation, a smaller notice and the same renderer.
  Keep speaker labels 8 dp above their Markdown messages, outside the message body.
  Disable baseline alignment between editor and circular action in horizontal composer rows.
- **Markdown:** CMU headings scale from 1 to 1.75 times body size, with a single break before
  the body. Lists use a 16 dp block margin. Inline code and fenced code use separate neutral
  backgrounds. Use one break around display TeX, not a blank paragraph between equations.
  Keep native inline baselines, existing formula overflow handling and selectable text. Native
  tables use a distinct header, 8 dp cell insets and a 192 dp column cap. Only an overflowing
  table scrolls sideways. Compact, nested and oversized tables keep the bounded Markwon fallback.
- **Figures:** align static inline previews to the reading gutter and bound their height to 384 dp,
  preserving aspect ratio. A tap opens the existing offline inspector at full cached resolution.
  Keep the accessible label, pan, zoom and Fit route. Never execute untrusted markup in the
  interface. A model review is not independent verification. File previews retain their native
  PDF or plain-text handling.
- **Composer:** one surface contains attachments, an unboxed editor that grows to five lines,
  attach, model, thinking level and the current action. The 13 sp selectors and compact text
  action retain 48 dp touch targets. Long model names ellipsize; the selector strip scrolls
  independently of the trailing action. The existing file/folder picker, stop, resume, retry and
  plan approval paths remain separate actions. Do not repeat idle or waiting text when the UI
  already explains the state. Keep interruptions, errors, queued guidance and graph work visible.
- **Active question:** the heading and Read lesson move with the scrolling question. Keep the
  multiline reasoning field and explicit Submit answer outside the scroll. Short forms return
  unused space to the lesson. Long forms reserve a quarter of the shared space for the lesson
  when possible. Checked single and multiple choices share a neutral fill and trailing tick;
  keep their separate native selection semantics. The slider changes tint by stop: 0, 30,
  50, 70, 90, 100 for native questions, 0 to 100 by 20 for legacy. “I don’t know” uses the same
  foreground as the answers, with 12 dp before confidence. Selecting it clears the other
  selections and hides confidence. Collapsing is not dismissal.
  Native checks require reveal before submission. Only the offline sample hides model and effort.
  Below 480 dp window height, editors scroll within one visible line and reading notes and
  reasoning take turns. Allow the system keyboard to use fullscreen editing in landscape.
- **Answered question:** show a textual result with a symbol when graded, the question, all
  options in their original order, then neutral self-reported confidence. Outline every option;
  highlight correct options in green and selected incorrect options in red, without visible prefixes.
  Expose the option status to screen readers. Without a key, highlight the selected option
  neutrally. Reasoning is expandable; reading notes remain independent.
  Corrections and written references start open for incorrect or ungraded responses. Do not
  grade missing keys or free text by inference.
  An assessment is a heading, readable strands and a summary, not a card per strand.
- **Learning plan:** show the saved session title and unique steps visited, including the current
  step. There is no completion or mastery flag. Connect the 28 dp numbered markers only for a
  single chain. For branches, name all immediate prerequisites in topological order instead of
  drawing a false path. A full-width row opens the dependency diagram in the offline inspector.
- **Research:** distinguish the question from source titles; retain metadata, limitations and the
  warning about unverified material.
- **Settings and transfer:** use full-row preferences with compact details. Import/export ripple
  covers the entire row, with the content inset. Keep file warnings beside those rows. Scan QR
  and manual pairing use equally wide actions, with each icon and label centered together.
  Show Send/Receive only when paired.
  Pending-transfer actions stay independent. About uses the installed build identity.

## Home and knowledge

Home presents search, the graph, an optional shortcut to the most recently updated saved session
and New session. Opening history never starts generation. Keep the sample graph separate and clearly
labeled; the drawer retains all recent sessions, rename/delete and Settings.

`GraphLayout` staggers occupied groups deterministically and fits their actual contents. The radius reflects incident edge count, capped
at six links for sizing. Multi-premise junctions are geometry, not selectable propositions. A
selection highlights direct relationships, including all legs of a joint argument, and dims
unrelated geometry. A single actionable tooltip names the selection. Native search and details
provide a non-Canvas route to the propositions and their sources.

Nodes, edges and regions share muted cluster colors, independent of achievement.
`KnowledgeGraphView` caches region paints and text measurements per snapshot and reuses a
4 dp screen-space occupancy grid for nodes, the selected tooltip and labels. Captions use a page-colored backing to interrupt edges. Cluster names
sit above the visible node bounds, not the tint radius, at overview. Sparse maps can show individual names immediately. Zooming to 1.6 times fit
reveals node labels, whose growth is capped at 1.35 times the scaled base size. Keep tap, pinch,
drag, double tap and overflow zoom. Toolbar Fit fades in only when the nonempty map is off
center or zoomed away from its fitted scale. Restoring the overview hides Fit. Dense views still suppress overlapping labels;
search is the reliable route to every node.

## Verification

Use debug **Sample lesson** for the real, offline session renderer and **Sample graph** for
illustrative topology. `MockLesson.RENDERING_SAMPLES` includes heading, list, callout, table, code,
diagram and math cases. Update the authored examples and fixture version when changing rendering.
The style reference is a specimen, not a separate design system. Follow [AGENTS.md](AGENTS.md)
for disposable-emulator testing, screenshot privacy and journey-test scope. Never weaken the
secure setup window, record credentials or treat fixture content as learner evidence. Check
large fonts, short windows, keyboard, Back, restoration, accessibility and reduced motion on the
actual affected paths. A build or a fixture test is not visual or live-provider acceptance.
