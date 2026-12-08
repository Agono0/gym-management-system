# SPEC_NOTES — Expressive button, icon-button and split-button sizes

Sources, all read on 2026-12-08:

- androidx.compose.material3 1.5.0 token sets, `compose/material3/material3/src/commonMain/
  kotlin/androidx/compose/material3/tokens/`:
  `ButtonXSmallTokens.kt`, `ButtonSmallTokens.kt`, `ButtonMediumTokens.kt`,
  `ButtonLargeTokens.kt`, `ButtonXLargeTokens.kt`, `IconButtonXSmallTokens.kt`,
  `IconButtonSmallTokens.kt`, `IconButtonMediumTokens.kt`, `IconButtonLargeTokens.kt`,
  `IconButtonXLargeTokens.kt`, `MeasurementTokens.kt`.
- https://m3.material.io/components/buttons/specs
- https://m3.material.io/components/icon-buttons/specs

M3 Expressive replaced the single 40dp button with a five-step size scale. The steps do not
scale one number: each carries its own container height, icon size, side space, icon-to-label
gap, label type role, pressed corner and outlined border width.

## Button (M3Button)

| Step | Class suffix | Height | Icon | Leading | Trailing | Icon gap | Label role | Square rest | Pressed | Outline |
|---|---|---|---|---|---|---|---|---|---|---|
| Extra small | `xs` | 32 | 20 | 12 | 12 | 4 | label-large | 12 | 8 | 1 |
| Small | `s` | 40 | 20 | 16 | 16 | 8 | label-large | 12 | 8 | 1 |
| Medium | `m` | 56 | 24 | 24 | 24 | 8 | title-medium | 16 | 12 | 1 |
| Large | `l` | 96 | 32 | 48 | 48 | 12 | headline-small | 28 | 16 | 2 |
| Extra large | `xl` | 136 | 40 | 64 | 64 | 16 | headline-large | 28 | 16 | 3 |

All values in dp. `ContainerShapeRound` is `corner-full`, so the resting radius of a round button
is half its height (16 / 20 / 28 / 48 / 68). `ContainerShapeSquare` is corner-medium on the two
small steps, corner-large on medium, corner-extra-large on large and extra large.
`PressedContainerShape` is corner-small on the two small steps, corner-medium on medium and
corner-large on large and extra large, and it is the shape the Expressive button morphs to while
held.

Small is the default, so a screen written before the scale existed keeps its layout. The label
role decides the face as well as the size: label-large and title-medium are 500-weight
(`Roboto Medium`), headline-small and headline-large are 400-weight (`Roboto Regular`), and the
stylesheet names the face because JavaFX resolves every weight below bold to Medium.

## Icon button (M3IconButton)

| Step | Class suffix | Height | Icon | Narrow | Default | Wide | Square rest | Pressed | Outline |
|---|---|---|---|---|---|---|---|---|---|
| Extra small | `xs` | 32 | 20 | 4 | 6 | 10 | 12 | 8 | 1 |
| Small | `s` | 40 | 24 | 4 | 8 | 14 | 12 | 8 | 1 |
| Medium | `m` | 56 | 24 | 12 | 16 | 24 | 16 | 12 | 1 |
| Large | `l` | 96 | 32 | 16 | 32 | 48 | 28 | 16 | 2 |
| Extra large | `xl` | 136 | 40 | 32 | 48 | 72 | 28 | 16 | 3 |

All values in dp. The container width is the icon plus the leading and trailing space of the
width step, so the default width of a round icon button equals its height and the button is a
circle; narrow and wide are shorter and longer rounded rectangles. The 48dp touch target is a
floor, not a fixed size: an extra-small container still sits in a 48dp target, and a large one
grows the target with it.

Small + default width is the default and is exactly the 40dp circle in a 48dp target that the
library shipped before the scale.

## Where the numbers live

`ButtonSize` and `IconButtonSize` carry every number above so code can lay a control out without
a stylesheet. `m3fx.css` carries the same numbers for the radii, padding and label faces, because
that is what a theme restyles. `ButtonSizeCssTest` compares the two, so a step cannot drift from
the rule that draws it. `ButtonSizeTest` pins the enums to the token table above.

## Honest scope

- The pressed corner switches at the frame the press starts (`:pressed` / `:key-armed`), it does
  not spring between the two radii the way Compose animates a shape. A spring on a JavaFX
  `-fx-background-radius` would mean rebuilding the background fill every frame; that is not in
  this change.
- Icon-button widths change the side space around the icon. There is no labelled icon-button
  variant here (Expressive has none either; a labelled button is `M3Button`).
- `M3SplitButton` keeps its own three sizes (`SMALL`/`MEDIUM`/`LARGE` at 36/40/48dp, set by
  `docs/SPEC_NOTES/button-fab.md`). They are not the five Expressive steps and this change does
  not move them; a split button is a composite of a button and an icon button, so re-cutting it
  onto the new scale is its own change.
- `M3ButtonGroup` keeps its connected-corner radii: its rules are more specific than the size
  rules, so a connected group is not re-cut by the step.
