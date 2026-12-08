# docs/agents/STATE.md — run state

**RUN COMPLETE (2026-11-21).** All 38 tasks DONE (lanes A/B/C + Q1-Q7). The final acceptance
matrix (80 captures, all screens x dark/light) passed with zero failures; final gates green.
Everything merged locally in linear history and shipped in a single push per the user's
directive. Parked candidates for any future run: idle-cost budgets (pulse beacon / glass
idle pause), M3FunnelChart monotonic guard, M3TextField 40dp icon hit target, availability
heatmap faint zero cells in light, membership floating bar overlap at 600dp, glass
tintLayer/specularRing 0x0 legacy children.

**Phase: P0 done → P1/P2/P3/P4 running as queued rounds.** Queue: `QUEUE.md` (authoritative
task list + round log). Audit details: `M3FX_AUDIT.md`, `APP_MAP.md`. Open items:
`OPEN_QUESTIONS.md`.

## Roles

- **Orchestrator** (main session): owns `docs/agents/*`, claims/review/merge, `./gradlew build`
  gate. **Push policy (user directive): merges stay LOCAL until all tasks are DONE — one single
  push to origin at the very end.** Does not implement lane tasks.
- **Worker A** (worktree `../gym-wt-A`, branch `agent/core`): lane A (m3fx-core), pools elsewhere.
- **Worker B** (worktree `../gym-wt-B`, branch `agent/controls`): lane B (m3fx-controls).
- **Worker C** (worktree `../gym-wt-C`, branch `agent/app`): lane C (gym app UI).

## What works (verified 2026-11-20)

- `./gradlew build` green at start commit; `:m3fx-core:test` 8 green; `:m3fx-controls:test`
  158 green. `runGym`/`runSamples` launch with zero exceptions.
- All 19 screens load their node tree from FXML through `FxmlSupport` (21 `.fxml` files, never delete).
- Theme pipeline seed→scheme→CSS works incl. dark toggle.

## What's broken / tracked

Everything in `M3FX_AUDIT.md` → mapped to tasks in `QUEUE.md`.

## Gates used at merge time

1. Worker-side: `./gradlew compileJava compileTestJava` + module tests green in worktree.
2. Orchestrator-side per merge: full diff review vs §9 checklist + anti-slop list; rebase onto
   main; `./gradlew build`; smoke-launch changed app (`runGym`/`runSamples`) — stderr clean
   (no exceptions, no CSS warnings, no unknown-icon warnings); screenshots for UI changes via
   `./gradlew screenshots`; then rebase-push to origin/main.
3. Never merge red. A worker's failing check = that worker fixes before re-submit.

## Verification evidence log

| Round | Gate | Result |
|---|---|---|
| 0 (baseline) | `./gradlew build` | green (pre-existing state) |
| 1 merges | `./gradlew build` after each ff-merge; `:m3fx-core:test` 23 green; `:m3fx-controls:test` 168 green | pushed a7f23de |
| 1 visual | customer-list screenshot on merged main | real 20-member roster, live KPIs, loading/empty states work; NEW finding: M3StatCard labels/badges truncate unreadably at 1024/1280 → task B10 |

## Round-1 learnings (workers, re-read)

- `M3LinearProgress` indeterminate was doubly broken (SPLINE crash + invisible bars) — fixed in
  B1; `UiKit.loadingState()` still uses `M3CircularProgress`, may switch back in C1 (polish).
- Worker A proved the vendored engine's pinned `ColorSpec2026` is upstream mcu-main design —
  OPEN_QUESTIONS #6 superseded; the genuine gap is only the unreachable API, now exposed (A1).
- Test harness: closing the last shown Stage kills the shared FX thread (implicit exit) —
  always `Platform.setImplicitExit(false)` when a test shows a Stage.
- First run on an empty DB seeds synchronously in the load task — screenshot settle may catch
  the loading state (re-run once seeded).

## Workflow rules (agents, re-read every task)

- Branch/worktree hygiene: claim → implement to completion → compile+tests → commit
  (conventional) → report to Orchestrator → wait for merge; before starting a new task,
  `git -C <worktree> rebase main` to pick up merged work.
- Spec-first: read the m3.material.io page + write `docs/SPEC_NOTES/<item>.md` before coding;
  unverifiable values → `// [VERIFY]` + OPEN_QUESTIONS.md.
- Tokens only in `m3fx-*`; no new runtime deps; no invented business rules (UML.md rules 1–19);
  no edits outside your task's files; `.fxml` files untouchable; honest reporting.
- Anti-slop (§3 of the prompt): no emoji icons, no lorem/fake filler, one primary action per
  region, real states (loading/empty/error/disabled), sentence-case verb copy, Material Symbols
  only, no hard-coded colors/radii/durations.

## Round-2 visual findings (baseline matrix, 1280 dark, on main a7f23de)

- **B11 (new lib bug)**: M3TextField resting-state label floats above an empty, unfocused field
  (equipment/membership/schedule/staff) — spec says label sits inside at rest. Queued.
- **C4**: live-workout emoji buttons render as tofu boxes; rep-counter minus button invisible;
  glass visor overlap clips VBT panel title. Schedule: only Mon–Wed demo columns; left rail
  field clipped under app bar.
- **C5**: equipment table empty ("No content in table") while footer claims "Showing 12 of 84";
  stock radios; emoji tofu in maintenance/delete buttons.
- **C6**: membership floating action bar OVERLAPS roster rows (Lena Fischer hidden); carousel
  tier title truncates ("YEARLY CYBER …", "BEST V…"); funnel is fake data.
- **C7**: staff Role/Status/Last-Login columns truncate ("RECEPTI…", "Suspen…", "2026-10-…") —
  pair with B6 DataTable width work; "Delete Staff" destructive text button needs error styling.
- **C3**: customer-profile biometric stat cards clip ("13.8 %", "142.5") — B10 covers the root
  cause; profile hero card is sparse; radar chart fine.
- **C6**: payment top-right receipt-lookup field is squeezed/clipped at 1280; stock radios in
  the settle form; stat badges truncate ("Pending settleme…").
- **C8**: availability is the WORST layout — duplicate overlapping title text, heatmap strip
  collides with the selected-slot glass panel; workout skeleton confirmed visually.
- **C7**: attendance occupancy gauge shows 140.9% while the cap math says 142/200 (71%) —
  display math wrong; RFID scanner panel text doubles (B12 ghost-text root).
- **C9**: progress heatmap footer garbled/overlapping streak text; trajectory spline renders a
  flat line from constant demo data (real records will fix the shape).
- **C8**: trainer-profile hero is mostly EMPTY whitespace at 1280 with a tiny "ER" avatar, and
  the capacity gauge shows 121.7% for 23/25 athletes (92%) — gauge + layout both wrong.
- **C9/login**: login standalone screen shows the B12 ghost-text on brand/status chips.
