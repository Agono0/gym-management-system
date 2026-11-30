# M3ButtonGroup — connected and standard button groups

A row of related buttons that either share one outline (connected) or keep their own pills
(standard), with the group owning selection so screens do not wire a `ToggleGroup` themselves.

## Layout
| Mode | Gap | Corner rounding |
|---|---|---|
| Connected (default) | 2dp | first button `20 0 0 20`, middle `0`, last `0 20 20 0` |
| Standard | 8dp | every button keeps its own 20px pill |

Corner rounding rides on the group's `connected` style class in `m3fx.css`, keyed by the
`first` / `last` classes the group puts on its edge buttons, so a group whose children change
restyles itself. Per-corner radii are not mirrored for RTL: JavaFX CSS cannot flip them, so an
RTL screen uses the standard layout (documented on the class).

## Selection
- `NONE` (default): the group is a plain action row; no button is ever marked.
- `SINGLE`: the group owns one `ToggleGroup`; `selectedIndex` follows the selected toggle.
- `MULTI`: buttons are toggleable independently; `getSelectedButtons()` returns the marked set
  and `selectedIndex` is the most recently activated button.

Selection state uses the buttons' existing `:selected` pseudo-class (`PressableControl`), not an
extra style class, so a themed `.m3-button:selected` rule applies unchanged.

## Fix that came with it
`PressableControl.setSelected` now guards its toggle-group sync against re-entrancy.
`ToggleGroup.selectToggle` calls back into `setSelected`, and the old code then called
`selectToggle` again, overflowing the stack on any programmatic deselect of a grouped toggle.

## Tests
`M3ButtonGroupTest`: connected/standard gap and edge classes, single/multi/none selection,
programmatic `setSelectedIndex`, and that a standard group never marks edges.
