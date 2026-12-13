# Reasoned — Perfetto / FrameTimeline investigation

**Question.** Which parts of the native lesson and graph UI block the main thread, and which
changes improve actual frame delivery rather than just moving work outside a trace marker?

**Result.** Keep bounded stream accumulation, completed inline formula reuse in the same TextView,
range-based code measurement and off-main graph label preparation. These reduce memory churn and
blocking work. **Streaming is not jank-free.** In particular, less layout work did not translate
to lower p95 across all math frames. No claim of sustained 120 fps or faster cold starts.

## Reproduction and scope

- Physical Pixel 8 Pro, Android API 37, 1008 × 2244. Max observed RenderRate 120 Hz, not locked.
  Reported thermal status 0 before each controlled recording. Other apps, clocks, refresh rate
  and system power policy were not controlled. No emulator data in these comparisons.
- Baseline A: `f535ac6`. B: working-tree runtime and rendering changes over that commit.
  Both used the same isolated, debug-signed, **non-debuggable**, shell-profileable, unminified
  variant built from the committed Gradle config. The owner's separate version bump was not used.
  The lab manifest removes INTERNET. No live chat, user data, account, fixture-test suite, or
  personal app installation was used. The temporary package was removed after capture.
- Local artifacts: `%TEMP%/reasoned-perf-f535ac6/` on the measurement host. Capture order:
  `A1.pftrace`, `B01.pftrace`, `B02.pftrace`, `A2.pftrace`, `A3.pftrace`, `B03.pftrace`.
  Each run had a fresh install/update of the isolated package, ART speed compilation, force-stop,
  one cold start into MainActivity and a deterministic replay. All six emitted replay.complete=1,
  passed final text/graph checks and had no nonzero trace error/data-loss stats. Perfetto trace
  processor v58.2. Do not publish raw system traces: they can contain unrelated process names.
- Local `baseline.patch` and `candidate.patch` each apply **independently** to a clean disposable
  checkout of f535ac6; both include the temporary replay and markers. Neither is for a release build.
  Run `gw ./gradlew.bat --offline :app:assembleDebug` in the corresponding checkout with JDK 21,
  then from the local artifact directory, using only the isolated APK and an unlocked target:

```sh
adb -s SERIAL install -r APK
adb -s SERIAL shell cmd package compile -f -m speed com.kkgosu.reasoned.perflab
python record.py SERIAL NEW_RUN_NAME
# Use a unique name ending in 2 to reverse the delta microbenchmark order.
# Run the SQL below with trace_processor query on NEW_RUN_NAME.pftrace.
```

  The local runner uses the official record_android_trace helper and trace.pftxt (20.5 s, 64 MiB).
  There was no existing Macrobenchmark module. No dependency, requested frame rate, tracing,
  test-only component, or build/signing change is included in the product. The device was left
  with its original Reasoned packages. Remove only the new lab package after reproducing.
- New session uses Home's real action. Lesson and graph replays mount the real LessonAdapter,
  UsableRecyclerView, lessonMarkdown and KnowledgeGraphView over the activity, not full session
  navigation. No network, disk checkpoint, or IME latency is included in the rendering replay.
  The 250-row history includes headings, lists, emphasis, code and math. Scrolling moves 210 px per
  Choreographer tick for 100 ticks in each direction; not a touch/fling benchmark. Each text run
  has 32 incremental snapshots ~100 ms apart with a tail jump. Math adds two inline expressions
  every fourth update. This models the legacy provisional display cadence, **not** per-token
  native teaching: native partials are buffered for failure recovery. Side chat writes at 500 ms.
- The graph replay uses ten clusters, n−10 within-cluster and n/5 extra links, long labels,
  50 zoom-in and 50 zoom-out ticks per size. The 100-node graph runs first. No pinch recognition,
  graph database read, or high-degree extreme is modeled.
- The final two isolated microtrials in each trace replay 2,000 six-character chunks into the
  real WireResponse.text callback on IO. Both verify the same 12,000-character result. Compare
  the old callback with the actual new appendLessonDelta helper **within B runs** (original then
  buffer in B01/B03; reverse in B02). This is accumulation only, not a whole provider request.
  The A harness also has an inline comparison, not used for this result.

## Measurements

Medians of three per-run values unless specified. UI p95 = 95th percentile of the main-thread
Choreographer#doFrame duration linked to a completed actual surface frame, not end-to-end frame
latency. FrameTimeline counts are summed across three runs. "First" is the first actual frame
end after the phase begins, a proxy, not time to fully interactive. Cold times are from the
Android startup module; data and filesystem caches were not cleared.

| Metric | A | B |
|---|---:|---:|
| Cold start (ms; individual) | 193 / 172 / 170 | 185 / 174 / 187 |
| New session first frame (ms) | 58.59 | 57.18 |
| First lesson list frame (ms) | 38.68 | 39.05 |
| Scroll UI p95 (ms) | 2.23 | 2.32 |
| Plain Markdown UI p95 (ms) | 15.46 | 15.25 |
| Math Markdown UI p95, all frames (ms) | 14.99 | 16.06 |
| Math UI p95, frames with a row bind (ms) | 17.89 | 17.76 |
| Math submit → next non-dropped frame end p95 (ms) | 28.58 | 27.89 |
| Math total doFrame wall time per run (ms) | 530.67 | 438.42 |
| Math row bind total (ms) | 236.15 | 219.49 |
| Math text layout count / total (ms) | 65 / 160.72 | 41 / 99.45 |
| Pending formula spans summed after text assignment | 288 | 16 |
| Math ART allocations (MiB) | 12.94 | 8.86 |
| Plain ART allocations (MiB) | 7.57 | 7.36 |
| Math ART GC count | 1 | 1 |
| Peak process RSS through zoom, before delta trials (MiB) | 254.31 | 252.73 |
| Peak anonymous RSS, same window (MiB) | 99.70 | 99.31 |
| 100 nodes: main-thread snapshot commit / first frame (ms) | 13.08 / 36.46 | 2.90 / 50.91 |
| 1000 nodes: main-thread snapshot commit / first frame (ms) | 49.58 / 83.60 | 1.63 / 69.08 |
| 100 / 1000 nodes: zoom UI p95 (ms) | 2.48 / 3.04 | 2.68 / 2.75 |
| Callback accumulation only, within B (ms) | 31.21 | 1.17 |
| Callback phase ART allocations, within B (MiB) | 51.88 | 0.24 |

| Scenario | Frames A / B | App Deadline Missed A / B | Dropped Frame A / B | Buffer Stuffing A / B |
|---|---:|---:|---:|---:|
| Long scroll | 603 / 603 | 0 / 0 | 0 / 0 | 0 / 0 |
| Plain stream | 195 / 195 | 1 / 4 | 45 / 35 | 70 / 70 |
| Math stream | 384 / 243 | 5 / 4 | 51 / 55 | 45 / 62 |
| Zoom 100 | 300 / 300 | 0 / 0 | 0 / 0 | 2 / 3 |
| Zoom 1000 | 300 / 300 | 0 / 0 | 0 / 0 | 3 / 186 |

- Fewer render passes change the math frame population (128 → 81 per run); the comparison of
  32 bind frames per run controls for this. Even there the dropped tags were 21 → 26 over
  96 bind frames per variant. Do not equate tags with missing answer chunks. Each final message
  matched a fresh render. The latency proxy counts from submit to the first non-dropped frame
  ending after a doFrame that started at or after submit; it cannot prove the exact pixel time.
- The remaining main-thread costs are native selectable text layout and drawing, not list diffing.
  In B, 33 math binds per run spent a median 61.35 ms parsing, 14.60 ms building spans and
  121.57 ms setting the text. Layout is partly nested in text assignment: do not sum overlapping
  counters. Markwon was recreating previously resolved inline formulas. A completed span is now
  reused only at the same inline ordinal with matching source after detach, once per assignment.
  The pending count is a proxy for work, not an instrumented count of successful TeX compilations.
  No global formula cache. Block TeX and formula-heavy changing expressions remain unmeasured.
- The old callback repeatedly copied the growing prefix. Buffering preserves the native 24,000
  character failure prefix, legacy checkpoint timing and the 6,000 character side-chat rejection
  rule. Allocation counts are process-wide ART bytes-allocated deltas, not retained objects.
  RSS was sampled at 250 ms, not PSS. No heap dump or allocation call-stack sampling on the phone.
- Label ellipsizing and measuring now run with a private paint on Dispatchers.Default before
  committing the snapshot. The 1.63 ms figure excludes the worker's 45.35 ms and dispatch,
  not a claim that the graph loads in 1.63 ms. Small graph first paint got slower. The 1000-node
  zoom Buffer Stuffing counts in B were 94, 91 and 1, versus 1, 0 and 2 in A. This is a real
  queueing risk despite low UI times, not proof of GPU saturation. In a separate exploratory
  trace (final2.pftrace), a 37.98 ms doFrame included 36.67 ms of postAndWait; RenderThread
  spent 43.55 ms in waitForBufferRelease. Investigate refresh transitions and buffer cadence
  independently of app CPU cost. Re-check on another device before tuning frame pacing.
- The isolated background-parser experiment (after1–3.pftrace) lowered some UI slices but
  increased the math update-to-next-frame proxy to a median 39.86 ms. Early holder binding
  (direct.pftrace) moved work outside doFrame and had a 143.60 ms latency outlier. Neither
  alternative, fixed-size override nor simple line breaking is in the product. Initial smoke,
  exploration and controlled comparisons are not pooled. No causal claim for small startup,
  RSS or scroll differences. Next: isolate long-text line breaking versus draw cost, capture
  real user-input latency in a signed test build and separately profile storage with offline data.

## Validated PerfettoSQL

Trace processor can label the early fork as zygote64. Identify the activity layer's UPID, not a
truncated process name. All phase membership is by start time; only complete intervals count.
The final RSS query excludes the artificial accumulation stress test. Frame classifications
come from FrameTimeline, not a fixed 16 ms heuristic.

```sql
INCLUDE PERFETTO MODULE slices.with_context;
INCLUDE PERFETTO MODULE android.frames.per_frame_metrics;
INCLUDE PERFETTO MODULE android.startup.startups;
INCLUDE PERFETTO MODULE slices.cpu_time;
CREATE OR REPLACE PERFETTO TABLE ph AS
 SELECT s.upid,s.name,s.ts,s.dur FROM thread_or_process_slice s
 WHERE s.upid IN (SELECT a.upid FROM actual_frame_timeline_slice a WHERE a.layer_name GLOB '*VRI-com.kkgosu.reasoned.perflab/*') AND s.name GLOB 'P.*' AND s.dur>0;

SELECT p.name,count(*) AS frames,round(percentile(s.dur/1e6,50),2) AS ui50,round(percentile(s.dur/1e6,95),2) AS ui95,round(max(s.dur)/1e6,2) AS uiMax,
 sum(a.jank_type GLOB '*App Deadline Missed*') AS missed,sum(a.jank_tag='Self Jank') AS self,sum(a.jank_tag='Dropped Frame') AS dropped,sum(a.jank_tag='Buffer Stuffing') AS stuffed,
 round((min(a.ts+a.dur)-p.ts)/1e6,2) AS firstEnd
FROM ph p JOIN android_frames f ON f.upid=p.upid AND f.ts>=p.ts AND f.ts<p.ts+p.dur
JOIN actual_frame_timeline_slice a ON a.id=f.actual_frame_timeline_id
JOIN slice s ON s.id=f.do_frame_id WHERE a.dur>0 AND s.dur>0 GROUP BY p.name ORDER BY p.ts;
SELECT p.name,CASE WHEN s.name GLOB 'Generating StaticLayout*' THEN 'textLayout' ELSE s.name END AS kind,count(*),round(sum(s.dur)/1e6,2),round(sum(t.cpu_time)/1e6,2),round(percentile(s.dur/1e6,95),2),round(max(s.dur)/1e6,2)
FROM ph p JOIN thread_or_process_slice s ON p.upid=s.upid AND s.ts>=p.ts AND s.ts<p.ts+p.dur JOIN thread_slice_cpu_time t ON s.id=t.id
WHERE s.dur>0 AND (s.name GLOB 'R.*' OR (s.name GLOB 'Generating StaticLayout*' AND s.tid=s.pid)) GROUP BY 1,2 ORDER BY p.ts,2;
SELECT t.name,max(c.value) FROM process_counter_track t JOIN process p on t.upid=p.upid JOIN counter c ON t.id=c.track_id WHERE p.upid IN (SELECT ph.upid FROM ph) AND (t.name GLOB 'bytes.*' OR t.name GLOB 'gc.*' OR t.name IN ('mem.rss','mem.rss.anon','replay.complete','RenderRate')) GROUP BY 1;
SELECT a.startup_type,a.dur/1e6 FROM android_startups a WHERE a.package='com.kkgosu.reasoned.perflab';
SELECT s.name,s.value FROM stats s WHERE s.severity IN ('error','data_loss') AND s.value!=0;
SELECT p.name,sum(c.value) AS pending FROM ph p JOIN process_counter_track t ON p.upid=t.upid JOIN counter c ON c.track_id=t.id AND c.ts>=p.ts AND c.ts<p.ts+p.dur WHERE t.name='math.pending' GROUP BY p.name;

CREATE OR REPLACE PERFETTO TABLE events AS
SELECT p.name AS phase,s.name,s.upid,s.ts,s.dur,lag(s.name) OVER w AS prior,lag(s.ts) OVER w AS prior_ts
FROM ph p JOIN thread_or_process_slice s ON p.upid=s.upid AND s.ts>=p.ts AND s.ts<p.ts+p.dur
WHERE p.name IN ('P.plain','P.stream') AND s.name IN ('R.worker','R.submit','R.ahead') AND s.dur>0
WINDOW w AS (PARTITION BY p.name ORDER BY s.ts);
CREATE OR REPLACE PERFETTO TABLE delivery AS
SELECT e.phase,e.ts,e.dur/1e6 AS submit_ms,
(min(a.ts+a.dur)-CASE WHEN e.prior IN ('R.worker','R.ahead') THEN e.prior_ts ELSE e.ts END)/1e6 AS latency_ms
FROM events e JOIN android_frames f ON f.upid=e.upid JOIN slice s ON s.id=f.do_frame_id AND s.ts>=e.ts
JOIN actual_frame_timeline_slice a ON a.id=f.actual_frame_timeline_id
WHERE e.name='R.submit' AND a.dur>0 AND s.dur>0 AND a.jank_tag!='Dropped Frame' GROUP BY e.phase,e.ts;
SELECT d.phase,count(*),round(percentile(d.latency_ms,50),2),round(percentile(d.latency_ms,95),2),round(max(d.latency_ms),2),round(percentile(d.submit_ms,95),2) FROM delivery d GROUP BY d.phase;

CREATE OR REPLACE PERFETTO TABLE binds AS
SELECT DISTINCT f.do_frame_id AS id FROM thread_or_process_slice s JOIN ancestor_slice(s.id) parent JOIN android_frames f ON f.do_frame_id=parent.id WHERE s.name='R.bind' AND s.upid IN (SELECT ph.upid FROM ph);
SELECT p.name, b.id IS NOT NULL AS binding,count(*) AS frames,sum(a.jank_tag='Dropped Frame') AS dropped,sum(a.jank_type GLOB '*App Deadline Missed*') AS missed,round(percentile(s.dur/1e6,95),2) AS ui95,round(sum(s.dur)/1e6,2) AS ui_total,
round(percentile(a.dur/1e6,95),2) AS frame95
FROM ph p JOIN android_frames f ON f.upid=p.upid AND f.ts>=p.ts AND f.ts<p.ts+p.dur
JOIN actual_frame_timeline_slice a ON a.id=f.actual_frame_timeline_id
JOIN slice s ON s.id=f.do_frame_id LEFT JOIN binds b ON s.id=b.id
WHERE a.dur>0 AND s.dur>0 AND p.name IN ('P.plain','P.stream') GROUP BY 1,2 ORDER BY 1,2;

SELECT t.name,round(max(c.value)/1048576,2) AS mib FROM process_counter_track t JOIN counter c ON t.id=c.track_id WHERE t.upid IN (SELECT ph.upid FROM ph) AND t.name IN ('mem.rss','mem.rss.anon') AND c.ts < (SELECT p.ts+p.dur FROM ph p WHERE p.name='P.zoom1000') GROUP BY 1;
```

Exploratory long-frame drill-down, after defining ph above:

```sql
INCLUDE PERFETTO MODULE slices.with_context; INCLUDE PERFETTO MODULE android.frames.per_frame_metrics; INCLUDE PERFETTO MODULE android.startup.startups; INCLUDE PERFETTO MODULE slices.cpu_time; CREATE OR REPLACE PERFETTO TABLE ph AS
 SELECT s.upid,s.name,s.ts,s.dur FROM thread_or_process_slice s
 WHERE s.upid IN (SELECT a.upid FROM actual_frame_timeline_slice a WHERE a.layer_name GLOB '*VRI-com.kkgosu.reasoned.perflab/*') AND s.name GLOB 'P.*' AND s.dur>0;

SELECT substr(s.name,1,42),round(s.dur/1e6,2),round(t.cpu_time/1e6,2),s.thread_name FROM ph p JOIN thread_or_process_slice s ON p.upid=s.upid AND s.ts>=p.ts AND s.ts<p.ts+p.dur JOIN thread_slice_cpu_time t ON s.id=t.id WHERE p.name='P.zoom1000' AND s.dur>7e6 ORDER BY s.dur DESC LIMIT 10;
```
