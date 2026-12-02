# Empty-state sweep — record and outcome

Twenty screens were rendered at 1280 dark, 2500 ms settle, and inspected one by one. The rule
for the sweep: render, then judge. A composition defect is not inferred from reading code.

**This file is the record. Keep it accurate when the statuses change, because the next person to
re-file one of these findings should find the answer here rather than rediscover it.**

## Findings and what happened to each

| # | Screen | What the render showed | Status |
|---|---|---|---|
| 1 | Payment | With no athlete resolved: the whole settle form drawn (item radios, method chips, amount field), **Record Payment** armed, and the balance line claiming `$0.00`. At 200% text it read `Athlete: No…` | **Fixed** — `#96` |
| 2 | Staff | Reassign Athlete Coach and Adjust Payment Record enabled with no row selected, while the four row actions were correctly disabled; the audit timeline's empty item drew a stray dash as its marker | **Fixed** — `#96` |
| 3 | Member dossier | `M--` sentinel in the identity pass, `-- kg` / `-- %` biometric tiles under a live header, **Save Changes** enabled with no member | **Fixed** — `#96` |
| 4 | Workout | An empty bordered rectangle under "Musculoskeletal Impact" | **Not a defect** — see below |
| 5 | Workout | Routine card drew a line containing only `·`; "Planned Tonna…" and "(no loads on the catal…" truncated | **Open** — stylesheet level |
| 6 | Equipment | "Asset State & Maintenance Controls" card with every control disabled under a live header | **Open** |
| 7 | Equipment | An empty rectangle where the 3D diagnostics should be | **Not a defect** — same cause as 4 |
| — | Member dossier | The capacity polygon drew a populated chart from hardcoded values (82, 64, 71, 88, 76, 69) | **Fixed** — `#99`, found in a separate render |

Five findings in the sweep: three real and fixed, two that were the capture rather than the app.
One more defect, the capacity polygon, came from a different render and is fixed.

## Why findings 4 and 7 are not defects

`M3AnatomyViewer3D extends M3Scene3D`. A 3D scene under a **software** graphics pipeline, which
is what the headless capture uses, renders nothing. The viewport is empty in a headless capture
because there is no GPU to draw it, not because the screen is broken. The equipment 3D
diagnostics is the same control family on the same pipeline.

Before filing an empty region as a defect, check whether the region is a 3D surface (`M3Scene3D`
and anything extending it) or glass over one. If it is, the capture cannot show it and the
finding belongs in the render's limits, not in a bug list.

## Why the routine card was reverted once

The first fix patched the pipeline item's detail join (`item[1] + " · " + item[2]`). It compiled,
it re-rendered, and the `·` line was unchanged, because the card on screen belongs to the
**loaded program version**, not the pipeline list. The change was reverted rather than merged.
Find the builder that produces what is on screen before patching it.

The telemetry overrun was also tried in the markup (`minWidth="0"`, `wrapText="true"` on the
labels and values, verified present in `build/resources/main/fxml/workout.fxml` after a
recompile) and the render still ellipsised. A style class is pinning the width or the overrun, so
the fix belongs in the stylesheet. Do not shorten the copy to fit: a label trimmed to its box is
how a UI ends up with sentences nobody wrote.

## Coverage: the light-theme and compact-width pass

The first sweep looked at 20 screens at 1280 dark only, which is a sweep with a hole in it: the
design notes show light mode, and the app runs as narrow as a phone. Both remaining passes were
run the same way, 20 screens each, 2500 ms settle.

**Light, 1280.** No empty-state defect beyond the ones above. The payment, staff, dossier,
equipment and workout empty states all read correctly on the light surface, and disabled controls
are visibly disabled rather than invisible. One note, not a defect: the workout's Musculoskeletal
glass viewport renders as a pale rounded box in light, because it is glass over a 3D scene the
software pipeline leaves empty. On a real GPU the scene is there; in a light capture the box
reads as a hole.

**Compact, 600.** These are responsive defects, not empty states, and they are the reason the
pass was worth running:

| Screen | What 600 px shows | Status |
|---|---|---|
| Staff | The two-column split does not stack. The roster table is squeezed to roughly 230 px and phone numbers wrap mid-number, with the overrides panel crammed beside it | Fixed. The panes stack below 1100 px, the width where the roster's five columns stop wrapping (clean at 1100, phone number wrapping at 1050). The header role badge also stopped ellipsising to `ROLE: NOT ...`: it keeps its text and the subtitle wraps instead. Renders in `renders/compact-staff/` |
| Trainer list | The hero title clips at the right edge, and the stat cards balloon to full width and full height | Open |
| Equipment | The ledger table clips its right-hand columns (Last Maint.) with no horizontal scroll | Open |
| Member dossier | "Save Changes" sits tight against the button's edge | Open |

None of these were visible at 1280 in either theme, which is exactly the hole the first sweep
had. They are recorded here rather than fixed in the sweep's PR, and fixed one per PR after it.
