# M3ActivityCalendar — footer layout (Q7)

52-week heatmap (7 × 53 canvas grid) with day/month labels, a stats footer
("Year N: X total workouts • Current streak • Longest streak") and the "Less → More" legend.

## Footer layout — measured, not assumed
- The stats string and the legend block (fixed 100px right-aligned span, `FOOTER_LEGEND_SPAN`)
  share one footer line when they fit: `statsWidth + 8px > gridWidth − 100px` decides
  (`FOOTER_SEGMENT_GAP`). Wide cards keep the original single-line look.
- Below ~600px card width (grid ~560px at 11sp label-small) the segments no longer fit:
  the footer stacks — stats line at `footerY`, legend line at `footerY + 16` — and the bottom
  padding grows 26 → 42 (`FOOTER_STACKED_BOTTOM`), shrinking the grid cells to pay for the row.
- The stacked stats copy wraps at its bullet separators (`footerLines`) into as many lines as
  the grid width needs, and the footer grows by `FOOTER_LINE_HEIGHT` per extra line. It used to
  ellipsize, which cut "Longest streak: N days" off a narrow card. A single segment wider than
  the grid is still ellipsized, and the full string is always set on `accessibleText` for
  assistive tech and stays the single source of truth for the numbers.
- Text is measured with an off-scene `Text` layout (`textWidth`) at the drawn footer font
  (label-small 11sp), never hardcoded pixel guesses.
- Weekday labels use the CLDR short name outside English (NARROW reduced Arabic weekdays to one
  ambiguous letter), and the label gutter is measured from the drawn names instead of a fixed
  32px, so a long localized name cannot run into the grid.
- Tests: `M3ActivityCalendarFooterTest` asserts the stack decision at the 420px card minimum,
  that every wrapped line fits, that no stat is truncated, and the wide single-line case.
