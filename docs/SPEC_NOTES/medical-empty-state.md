# Medical Profile — rule-3 empty state (app copy pass)

The on-demand empty state of `MedicalProfileController` (`emptyStateContainer`, a centered
`VBox` overlaying the console under `medical-profile-root`).

## Margins and wrap — measured, not assumed

- The overlay pane is a plain centered `VBox` with no padding, so its widest child (the
  single-line helper label) pinned the pane to the window edges: the helper clipped at
  "…Create one on dema…" at 600px and the FILLED button stretched edge-to-edge
  (`VBox.fillWidth` resizes children whose maxWidth allows it — `Region` default is infinite).
- Fix, in the controller only:
  - `emptyStateContainer` padding `Insets(24)` — side margins at every width.
  - The helper label wraps (`wrapText` + `TextAlignment.CENTER`) with `maxWidth(460)` so the
    sentence breaks to two centered lines instead of clipping.
  - `btnCreateProfile.setMaxWidth(Region.USE_PREF_SIZE)` — the FILLED button keeps its
    preferred width inside the centered pane instead of going full-bleed.
- The dossier field supporting texts ("Press Enter or + Add Allergy Tag to chip it" and
  friends) were checked against the clinical zone's 380px minimum: all fit on one line at the
  11px support size, no wrap needed there.
- No token or CSS change: the empty-state pane keeps its `empty-state-pane` style class and
  every color keeps coming from the theme roles the m3fx controls already resolve.
