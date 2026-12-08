# SPEC NOTES — m3fx conformance pass: component typography, colour roles, modal motion

Written before the change, per the multi-agent protocol. Scope: `m3fx-controls` only.

## Sources

- `androidx.compose.material3` generated token sources, **VERSION 41.1.19** (the version
  `MotionTokens` already pins), fetched 2026-12-09 from
  `https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/`
  — `AppBarSmallTokens.kt`, `AppBarMediumTokens.kt`, `AppBarLargeTokens.kt`,
  `NavigationBarTokens.kt`, `PrimaryNavigationTabTokens.kt`, `SecondaryNavigationTabTokens.kt`,
  `ChipsTokens.kt` (+ the four chip variants), `OutlinedSegmentedButtonTokens.kt`,
  `ListTokens.kt`, `DialogTokens.kt`, `SnackbarTokens.kt`, `PlainTooltipTokens.kt`,
  `RichTooltipTokens.kt`, `BadgeTokens.kt`, `SearchBarTokens.kt`, `SearchViewTokens.kt`,
  `DatePickerModalTokens.kt`.
- `androidx.compose.material3` component sources for the two roles that have no typography
  token of their own: `Menu.kt` (`ProvideTextStyle(MaterialTheme.typography.labelLarge)` for
  menu content).
- `TypeScale` in `m3fx-core` for the role values themselves (already pinned by
  `TypeScaleCssTest`).

## What was wrong

The stylesheet applied the type scale's **sizes** to component rules but often dropped its
**face**, and two component sizes were one step off. JavaFX resolves the Roboto family's
default weight to the regular face, so a rule that sets only `-fx-font-size: 14px` on a
`label-large` component renders at regular weight instead of medium. None of this shows up in
a compile or a layout test.

## Mapping and fixes

| Component selector | Token | Role | Before | Now |
|---|---|---|---|---|
| `.m3-top-app-bar-title` | `AppBarSmallTokens.TitleFont` | title-large | 22 / regular | unchanged |
| `.m3-top-app-bar-medium .m3-top-app-bar-headline` | `AppBarMediumTokens.HeadlineFont` | headline-small | **28** | **24** |
| `.m3-top-app-bar-large .m3-top-app-bar-headline` | `AppBarLargeTokens.HeadlineFont` | headline-medium | **32** | **28** |
| `.m3-navigation-label` | `NavigationBarTokens` label | label-medium | 12 / regular | 12 / medium |
| `.m3-tabs .tab-label` | `PrimaryNavigationTabTokens` | title-small | 14 / regular | 14 / medium |
| `.m3-tabs-secondary .tab` | `SecondaryNavigationTabTokens` | title-small | 14 / regular | 14 / medium |
| `.m3-chip-text` | `ChipsTokens` and the chip variants | label-large | 14 / regular | 14 / medium |
| `.m3-segmented-segment` | `OutlinedSegmentedButtonTokens` | label-large | 14 / regular | 14 / medium |
| `.m3-menu-item .label` | `Menu.kt` menu content | label-large | 14 / regular | 14 / medium |
| `.m3-fab-menu-label` | FAB menu item label | label-large | 14 / regular | 14 / medium |
| `.m3-list-overline` | `ListTokens.ItemOverlineFont` | label-small | **12** / regular | **11** / medium |
| `.m3-list-headline` | `ListTokens.ItemLabelTextFont` | body-large | 16 / regular | unchanged |
| `.m3-list-supporting` | `ListTokens` supporting text | body-medium | 14 / regular | unchanged |
| `.m3-dialog-title` | `DialogTokens` headline | headline-small | 24 / regular | unchanged |
| `.m3-dialog-content` | `DialogTokens` supporting | body-medium | 14 / regular | unchanged |
| `.m3-snackbar-text` | `SnackbarTokens` content | body-medium | 14 / regular | unchanged |
| `.m3-snackbar-action` | `SnackbarTokens.ActionLabelTextFont` | label-large | 14 / medium | unchanged |
| `.m3-tooltip` | `PlainTooltipTokens` | body-small | 12 / regular | unchanged |
| `.m3-tooltip-rich-title` | `RichTooltipTokens` title | title-small | 14 / medium | unchanged |
| `.m3-tooltip-rich-body` | `RichTooltipTokens` content | body-medium | 14 / regular | unchanged |
| `.m3-badge` | `BadgeTokens.LargeLabelTextFont` | label-small | 11 / regular | 11 / medium |
| `.m3-search-input` | `SearchBarTokens.TextFont` | body-large | 16 / regular | unchanged |
| `.m3-search-suggestions .list-cell` | `SearchViewTokens.TextFont` | body-large | **14** | **16** |
| `.m3-calendar-weekday` | `DatePickerModalTokens.WeekdaysLabelTextFont` | body-large | **12**, on-surface-variant | **16**, on-surface |

Every newly named face also has its `.root.rtl` counterpart in the Arabic block, which
`TypeScaleCssTest.everyLatinFaceHasAnArabicCounterpart` enforces.

`ComponentTypographyCssTest` pins the whole table, so a size or face can no longer drift from
the token that defines it.

## Colour roles audited

Checked every component container/on- pair in `m3fx.css` against its token: dialog
(`SurfaceContainerHigh`), menu (`SurfaceContainer`), search field (`SurfaceContainerHigh`),
bottom sheet (`SurfaceContainerLow`), modal side sheet (`SurfaceContainerLow`), plain tooltip
(`InverseSurface`/`InverseOnSurface`), snackbar (`InverseSurface`), navigation bar
(`SurfaceContainer`), top app bar (`Surface`), chips and list items. Three mismatches, all
fixed:

| Selector | Token | Before | Now |
|---|---|---|---|
| `.m3-chip-suggestion` label | `SuggestionChipTokens.LabelTextColor` = on-surface-variant | on-surface | on-surface-variant |
| `.m3-chip-suggestion` container | `SuggestionChipTokens.ElevatedContainerColor` = surface-container-low at elevation level 1 | transparent with an outline | surface-container-low, no outline, level-1 shadow |
| `.m3-navigation-item:selected .m3-navigation-label` | `NavigationBarTokens.ItemActiveLabelTextColor` = secondary | on-surface | secondary |

The last two are visible changes: suggestion chips lose their outline and pick up the elevated
surface, and the active navigation label turns secondary instead of near-black. Both are the
token's value, not a taste call; they are easy to revert on request. `ControlsCssSpecTest`
pins them.

## Deliberately left alone

- **Emphasized roles.** `TypeScale.ALL_EMPHASIZED` exists and stays available, but no
  component token in 41.1.19 references an emphasized role, so wiring one into a component
  would be invention, not conformance. The roles remain for callers who want them.
- **Buttons and icon buttons.** Size and shape are another lane's PR (#155, merged as
  `80b65c6`); their label is `label-large` and already correct.
- **Three-line list items** use `title-medium` for the headline in Compose. `M3ListItem`
  renders one headline style for every line count, so the 16sp `body-large` rule is the
  closest honest mapping until the control grows per-line-count type.
- **Chart, 3D, glass and workout HUD packages** keep their own text styles: they are not
  M3-specified components, and the app lane owns their look.

## Badge: text mode (from a screen report)

`M3Badge` derived its text from `count` only, and set the `:dot` pseudo-class whenever the
count was zero. A screen that needed a version chip (`v3`) therefore got a 6dp dot whose text
was clipped. The control now has a `label` mode: a non-blank `label` renders as the large badge
(`BadgeTokens.LargeLabelTextFont`, 16dp container, `:text` pseudo-class), the count is ignored
while a label is set, and clearing the label returns the badge to count/dot mode. M3 sizes the
large badge for a short label (the spec caps it at four characters); the control renders what
it is given rather than silently truncating a caller's string.

## Motion: modal and sheet entry

`OverlayLayer` entered modals and sheets with `MotionUtil.slideIn`, a fixed 300ms
`DURATION_MEDIUM_2` timeline on the emphasized-decelerate curve. M3 Expressive container
transforms are spring driven, and the library already owns the scheme-routed spring grid, so
`MotionUtil.slideInSpring` now drives the same 24px/48px offset on `SpringAnimation.DEFAULT`
(spatial: `SPATIAL_EXPRESSIVE_DEFAULT`, or `SPATIAL_STANDARD_DEFAULT` under the standard
scheme) with opacity on `SpringAnimation.GENTLE` (effects, critically damped). Reduced motion
snaps both, as `SpringAnimation` does for every other spring. The transient snackbar keeps its
short fixed slide: it is a 16px nudge, not a container transform.

## Not verifiable here

No local build or launch in this lane (no gradle, no toolkit). Compilation and the JUnit suites
are proven by the GitHub Actions run on the PR; the visual result of the type changes needs one
look at the gallery on a machine with a display.
