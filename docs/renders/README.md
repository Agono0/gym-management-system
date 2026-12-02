# Renders — what is here, how to reproduce it, and what the captures cannot show

Every image here came from the app's own screenshot harness, not from a hand-run tool.

```
xvfb-run -a ./gradlew screenshots -PshooterArgs="--screens=<keys> --widths=1280 --themes=dark --lang=<en|ar> --scale=<1|2> /tmp/out"
```

- The harness waits **2500 ms** before snapping (`-PsettleMs` overrides). 900 ms photographed
  async screens mid-load and read as a false empty.
- `--scale=2` doubles the m3fx type-scale classes, so a capture shows the 200% text state.
- `--lang=ar` mirrors the scene and uses the bundled Arabic face.

## What a headless capture cannot show

**A software graphics pipeline draws nothing in a 3D surface.** `M3Scene3D` and anything
extending it (`M3AnatomyViewer3D`, the equipment 3D diagnostics) render empty under Xvfb, and so
do glass surfaces that need a real pipeline. An empty viewport in one of these images is expected
behaviour, not a broken screen.

This has already produced two false findings in the empty-state sweep. If a region looks empty,
check whether it is a 3D or glass surface before writing it up. See
[`../EMPTY_STATE_SWEEP.md`](../EMPTY_STATE_SWEEP.md).

## The sets

| Folder | What it holds |
|---|---|
| `glass-ab/` | The M3-surface and Liquid-Glass treatments at 100% and 200% text, from `./gradlew glassAb`. Option D (`m3GlassBalanced`) is the default card surface; A is kept for backdrop-independent surfaces |
| `motion/` | The motion strip: page enter and exit on M3 springs, from `./gradlew motionStrip` |
| `empty-states/` | Before/after for the payment, staff and member-dossier empty states, English and Arabic, at 100% and 200% text |
| `capacity/` | The capacity polygon with no invented figures, English and Arabic |
| `compact-staff/` | The staff screen at 600 and 1280 in both themes, plus the 1100/1099 pair that brackets the width where the two panes stop sharing a row |
