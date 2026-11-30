# M3LoadingIndicator — Expressive indeterminate loader

Expressive replacement for the spinner: one shape that rotates while it morphs between a
rounded square and a circle, so the loader reads as a single continuous object rather than a
dash chasing a track.

## Numbers used
| Token | Value | Source |
|---|---|---|
| Default size | 48dp | M3 loading-indicator container size |
| Shape side | 62% of the size | keeps the shape inside the 48dp touch/padding envelope |
| Corner radius, rounded-square end | 18% of the side | squircle corner at the start/end of the cycle |
| Corner radius, circular end | 50% of the side | half the side is a circle |
| Cycle | 1.6s per rotation + morph | Expressive "slow spatial" feel; one full turn per morph |

The morph is `r(phase) = side · (0.18 + 0.32 · (1 − cos 2π·phase)/2)`, so phase 0 and phase 1
are the same frame: the cycle repeats without a visible seam. Rotation is `360° · phase`.

## Behavior
- `start()` / `stop()` / `isRunning()`; `start()` is idempotent.
- `autoStart` (default true) starts the cycle when the indicator joins a scene and stops it
  when it leaves; an explicit `stop()` suppresses auto-start until `start()` is called.
- `MotionTokens.isReducedMotion()` draws one static frame and runs no animation.
- Accessible role `PROGRESS_INDICATOR`, accessible text "Loading".

## Deliberate scope
Indeterminate only. The determinate Expressive loading indicator (a shape that fills as a
value advances) is not implemented; a screen that knows its progress uses `M3LinearProgress`
or `M3CircularProgress` instead.

## Tests
`M3LoadingIndicatorTest`: default size and pref size, corner-radius bounds and wrap continuity,
phase advance/wrap, and the start/stop contract.
