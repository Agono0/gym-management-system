# COVERAGE.md — m3fx component + feature checklist

> Honest scope: M3 is a design spec, not a code package. This file tracks what is actually built.

## Systems

- [x] Color / dynamic color (9 variants, all roles, contrast levels)
- [x] Dark theme (M3Theme dark flag + demo toggle)
- [x] Contrast levels (0.0 / 0.5 / 1.0 passthrough)
- [x] Typography (15 roles + 15 emphasized, Roboto and Noto Sans Arabic bundling hook via M3Fonts; every component rule pinned to its androidx typography token by `ComponentTypographyCssTest`, see `SPEC_NOTES/conformance-pass.md`)
- [x] Shape (7 sizes + 2 Expressive)
- [x] Elevation (levels 0-5 → DropShadow + animate)
- [x] State layers (CSS layered alpha vars + shared overlay helper, focus rings everywhere)
- [x] Ripple (shared helper, wired into buttons, icon buttons and clickable cards)
- [x] Motion easing (standard/emphasized/accelerate/decelerate + spring interpolator)
- [x] Motion spring physics (SpringAnimation mass-spring-damper integrator + presets; modal and sheet entry settle on the scheme's spatial spring)
- [x] Icons (M3Icon glyph/SVG wrapper + bundled 26-path Material Symbols catalog, Apache 2.0)
- [x] Adaptive layout (window size classes + M3AdaptiveScaffold bar↔rail↔drawer)

## T1

- [x] Button (filled/tonal/outlined/elevated/text, icon+label, toggleable)
- [x] Icon button (standard/filled/tonal/outlined + toggle)
- [x] FAB (small/medium/large/extended + Expressive FAB menu)
- [x] Wavy progress (Expressive) + loading handled by indeterminate modes
- [x] Text field (filled/outlined, floating label, supporting text, icons, error, counter)
- [x] Checkbox (incl. indeterminate) / Radio / Switch (incl. icon thumb)
- [x] Chips (assist/filter/input/suggestion)
- [x] Divider / Badge (dot, count and short text) / Tooltip (plain+rich)
- [x] Progress (linear determinate+indeterminate, circular, wavy Expressive)
- [x] Slider (continuous/discrete with stops, range)

## T2

- [x] Top app bar (small/center-aligned/medium/large)
- [x] Navigation bar / rail / drawer (standard+modal)
- [x] Tabs (primary/secondary)
- [x] Dialog (basic/fullscreen, overlay layer)
- [x] Snackbar (queue + action)
- [x] Menu / Select (dropdown)
- [x] List item (1/2/3-line, leading/trailing)
- [x] Bottom sheet / Side sheet (standard+modal)
- [x] Date picker (M3-styled input + native popup fully M3-themed + full M3DateDialog calendar grid)
- [x] Time picker (input mode + AM/PM)
- [x] Search bar (suggestions view, popup + overlay-with-scrim modes)
- [x] Segmented button (+ Expressive button-group look)

## T3 (Expressive & Stretch Completed)

- [x] Split button (M3SplitButton: filled/tonal/outlined/elevated, XS/S/M/L, animated chevron, attached M3Menu)
- [x] Toolbar (M3Toolbar: docked and floating, horizontal/vertical, standard & vibrant styles)
- [x] Carousel (M3Carousel: multi-browse & hero layouts, drag/swipe gestures, spring snap physics)
- [x] Circular progress (M3CircularProgress: canvas arc sweep with authentic M3 indeterminate physics + determinate)
- [x] Shape morphing (M3ShapeMorph: animated polygon & corner interpolation via Canvas GraphicsContext, 0 NPEs)
- [x] Motion spring physics with velocity preservation (interruption resilience across rapid taps & retargets)
- [x] Public overlay facade (M3Overlay with isolated modal, sheet, and transient layers resolving cross-dismissal bugs)
- [x] Chips (M3Chip: assist, filter, suggestion, and closable input chips with onClose callback & trailing close icon)
- [x] Search Bar (M3SearchBar: robust suggestion filtering with preserved master dataset)
- [x] Top App Bar (M3TopAppBar: true symmetric center-aligned layout for title + nav + actions)
- [x] Bundled Material Symbols Catalog (M3Icons: 33 vector icons including navigation, settings, chevrons)
- [x] Cyber Analytics & Charts (M3SplineChart, M3BarChart, M3DonutChart, M3Sparkline, M3Heatmap, M3RadarChart, M3GaugeChart, M3ScatterPlot with OLS regression, M3FunnelChart with stage drop-off badges, M3ActivityCalendar 52-week annual punch-card heatmap)
- [x] Hardware-Accelerated 3D & Hologram System (M3TiltCard3D with 2.5D perspective shear matrix & zero BoxBounds CCE, M3Scene3D, M3ModelViewer3D with 12 commercial gym equipment models, M3AnatomyViewer3D, M3GyroRing3D)
- [x] Futuristic Visual Effects & Shaders (M3GlassPane, M3GlowShadow, M3ParticleCanvas, M3Scanline, M3Hologram, M3PulseBeacon)
- [x] Enterprise Data & Telemetry (M3DataTable, M3StatCard, M3Timeline, M3Stepper, M3SpeedDial)
- [x] Workout control set (M3WorkoutHUD, M3RepCounter with kinetic spring bounce & cadence, M3HeartRateZones 5-zone cardiac intensity, M3IntervalTimer HIIT/Tabata countdown) — library controls; the app no longer composes them into a screen (Dec 2026)
- [x] Interactive Gym Facility Floorplan (M3GymFloorMap: 2D/2.5D blueprint, zone status, equipment occupancy pins, and 1-click 3D inspector linking)
- [x] Global Spotlight Command Palette (M3CommandPalette: Ctrl+K / Cmd+K floating glassmorphic spotlight, fuzzy search, categorized action runner)

## Liquid Glass (Apple iOS 26)

The `io.m3fx.controls.glass` package per `docs/SPEC_NOTES/liquid-glass.md` (closes the
`DECISIONS.md` 72 follow-up):

- [x] `M3GlassPane` (Control + `GlassPaneSkin`): cached backdrop snapshot → Gaussian blur
      (16px regular / 4px clear) → `DisplacementMap` refraction → saturation lift (+0.18 / +0.10)
      → optional 0.25-alpha tint → specular rim (0.35, 110°) + 1px edge stroke → drop shadow →
      unblurred content on top; factories `regular()` / `clear()` / `of(params)`; full property
      pipeline (`glassEffect`, `variant`, `tint`, `shape`, `blurRadius`, `cornerRadius`,
      `glassOpacity`, `refraction`, `specular`, `specularAngle`, `saturation`,
      `maxDisplacement`, `interactive`, `shadow`); `invalidateBackdrop()` for animated backdrops
- [x] `GlassEffectParams` — immutable fluent bundle (`variant` / `tint` / `interactive` /
      `in(shape, radius)`), spec defaults (regular, untinted, non-interactive, capsule, r16)
- [x] `GlassRefraction` — pure math: convex/concave/lip height profiles, Snell n=1.5 ray
      simulation (127 rays per bezel, mirror-symmetric, normalized), `FloatMap` encoding
      (offset 0.5, x→R / y→G, `value = 0.5 + offsetPx / maxDisplacement`)
- [x] `GlassMorph` — FLUID-spring (`MotionTokens.fluidSpring()`, 0.82/6.0) pane-to-pane morph and
      `morphToBounds(Node, Bounds)`; transform-only, cancel-safe
- [x] `M3GlassEffectContainer` — spacing merge (default 40), shared union-outline bridge,
      `registerGlass` / `morphTo` (the `glassEffectID` + `@Namespace` pattern)
- [x] `GlassAdaptivity` — luminance → variant/scrim/foreground suggestions (documented
      thresholds: 0.5 midpoint, 0.25 clear band, 0.35 scrim reach, 0.55 max scrim)
- [x] Tests (FX-latch pattern): `GlassRefractionTest` (profile endpoints + monotonicity, FloatMap
      dimensions + neutral 0.5 offsets, mirror-symmetric bezel displacement,
      refraction-linear / maxDisplacement-as-external-scale encoding, radius clamping),
      `GlassEffectParamsTest` (defaults, fluent immutability, null fallbacks),
      `GlassAdaptivityTest` (documented threshold → suggestion table, scrim taper, luminance
      measurement, foreground polarity)
- [x] Gym app integration — floating chrome only (why: `DECISIONS.md` 74): splash CLEAR glass
      panel over a particle backdrop, REGULAR interactive login card, command-palette card,
      payment receipt bottom sheet, membership detail side sheet

Simplified vs Apple (honest scope):

- [ ] Merged outline is the rounded **convex hull** with an area-weighted radius — not a true
      metaball / signed-distance-field blend; no concave "neck" curves where two blobs join.
- [ ] Backdrop is a **cached snapshot** (invalidated on scene/parent/layout/size/theme change),
      not a live per-frame blur; content animating behind glass needs `invalidateBackdrop()`.
- [ ] Chromatic aberration at the rim — **deferred** (spec pipeline item; no JavaFX-native
      per-channel displacement without stacking three DisplacementMaps).
- [ ] Adaptation is single-signal (average luminance); Apple also weighs backdrop variance.
- [ ] `GLASS` / `GLASS_PROMINENT` button + card variant styling and `ToolbarStyle.GLASS` via
      `glass.css` — variant wiring lands separately from the core package.

## Gym Management System (the `com.gym` app)

The graded deliverable, built on m3fx. Current state:
`MainApp` hosts the M3 / M3 Expressive flagship gallery showcase & 18-screen interactive viewer;
`GymApp` launches the standalone application shell. The backend persistence layer (`model/`, `dao/`,
`util/`, `exception/`) is built for Milestone 2 with SQLite-JDBC (`gym.db`), automated 13-table DDL,
and binary object serialization (`SerializationUtil`). The UI controllers load their screens from FXML
(`Screen` + `ScreenController` + `FxmlSupport`) and call the concrete DAOs.

- [x] `MainApp` flagship M3 gallery (interactive showcase, seed picker, light/dark, 9 variants, contrast, spring playground, 18-screen FXML viewer)
- [x] `GymApp` standalone desktop application launcher (`./gradlew runGym`) — theme pre-registered, maximized-before-show, `Platform.exit()`-only shutdown, daemon freeze watchdog
- [x] Launch gates (splash → glass login → morph into the shell) via `LaunchGateController`, shown when the launch arguments ask for it (`GymApp.main` appends `--launch-gates`)
- [x] All 18 UI screens implemented in `src/main/java/com/gym/controller/` (each with its `fxml/` file) and registered in `Screen.java`
- [x] All 19 controllers in `src/main/java/com/gym/controller/` (`AppShellController` + 17 screen controllers implementing `ScreenController`, plus `LaunchGateController`)
- [x] Wired UI demo flows across screens (trainer list → trainer profile, customer list → customer profile, dashboard end-shift → login gate, payment record, attendance check-in)
- [x] Responsive Viewport & Side Menu Scrolling: `ScrollPane` integration for `M3NavigationRail` and `M3NavigationDrawer`
- [x] Strict compile — `-Xlint:all,-processing` enabled everywhere with no truncation (`-Xmaxwarns 10000`), UTF-8 forced, and the build is warning-clean
- [x] Backend domain model, concrete SQLite DAOs, and exceptions (`13` `Serializable` entities, `11` enums, `13` concrete DAOs with `UML.md` format/FK/uniqueness/rule validation guards, `DatabaseConnection`, `SerializationUtil`, `GymException`/`ValidationException`/`DatabaseException`) — **shipped (Milestone 2 + Decision 78)**; abstract service tier retired for beginner simplicity (`DECISIONS.md` 77)
- [x] SQLite auto-bootstrapping schema (`DatabaseConnection.initializeDatabase()` DDL creating all 13 tables) + binary serialization (`SerializationUtil.saveToFile` / `loadFromFile`) — **shipped (Milestone 2)**
- [x] Terminal UI Workflow Console (`com.gym.cli`, `runCli` / `run-cli.bat`, `DECISIONS.md` 78): SQLite Login Gate (`Rule 16` active/RBAC checks), interactive Modules `[1]`–`[10]` (Member 360, Coaches/Slots/Subs, Memberships Freeze/Unfreeze/Renew, Schedule/State Machine, Live Workout HUD, Attendance Rule 5, Payments XOR/Void/Balance, Equipment Floor Map, Staff RBAC, `.ser` Export/Load + `DatabaseException` Traps), and `[T]` TA Showcase (22/22 automated sandbox suite + category picker) — **shipped**
- [x] Milestone 3: all UI controllers connect to the shipped SQLite DAOs through the
      `com.gym.ui.Data`/`UiKit` real-data layer (`DECISIONS.md` 80-82) — per-batch rule coverage
      below; `src/test/` holds `DataAuthenticateTest` (rule-16 login), while the JUnit 5 suites
      for `:m3fx-core` and `:m3fx-controls` remain active.

## Real-data app pass (Nov 2026) — Milestone 3 DAO wiring (C0-C10)

All 18 screens + shell render and mutate live SQLite data (`gym.db`) through the
`com.gym.ui.Data` snapshot/submit plumbing and `UiKit` shared helpers (`DECISIONS.md` 80-82).
Rule coverage per batch (UML.md rules 1-19):

- [x] C0 shared foundation — `com.gym.ui.Data` (snapshot loadAsync/submit threading),
      `UiKit` (findById, feedback layer, confirm dialog, loading/empty/error states,
      form rows, looked-up theme colors), `DemoSeeder` (rule-valid seed: 20 customers,
      6 coaches, memberships/payments/sessions/slots incl. rule 12 XOR + rule 19 void pair)
- [x] C1 shell + login — width-class reflow (compact bottom bar, medium collapsed rail,
      expanded rail, large padding), real rule-16 login (AdministratorDao, inactive refused),
      real Help dialog, 600dp stage minimum
- [x] C2 anti-slop sweep — Material Symbols only (emoji purged), theme-role colors via
      `UiKit.themeRole` (no hardcoded hex in controllers), dashboard 600dp reflow
- [x] C3 dashboard + customers — rule-5 check-in (same-day updates), rule-17 slot occupancy,
      rule-18 agenda confirmations, rule-6 revenue, rule-15 cohort, rule-16 login
      (`DataAuthenticateTest`), honest empty agenda
- [x] C4 schedule + live HUD — rule-1 booking (slot-in CONFIRMED / outside REQUESTED /
      admin override), rule-10 cancel with reason verdict, rule-17 capacity, rule-18
      lifecycle; 7-day real week navigation; HUD runs a real CONFIRMED session with
      SIMULATED-telemetry labeling
- [x] C5 equipment + floor map (Worker A batch) — rule-4 delete/RETIRED semantics,
      rule-13 condition/status editors, real floor occupancy
- [x] C6 membership + payment — rule-7 freeze/unfreeze/renew (CLI-mirrored arithmetic),
      rule-6 outstanding balance (mirror of the CLI computation), rule-12 record (exactly one
      link), rule-19 void fields + replacement payment (no hard delete), receipt preview
- [x] C8 trainers + availability + workout — rule-15 authoritative roster, rule-8 slot editor
      (start<end, caps), rule-17-guarded slot delete, rule-11 program versioning
      (creator = rule-15 coach), real version history
- [x] C9 progress/medical/login remainder (Worker A batch) — rule-3 medical profiles

QA passes (evidence in `docs/agents/STATE.md` + session reports):

- [x] Q1 animation-spec pass (Worker A/B batch)
- [x] Q3 keyboard pass (Worker B batch)
- [x] Q4 resize pass — 600/1280 matrices per screen batch; dashboard/availability reflow fixed
- [x] Q5 performance + memory pass — idle CPU measured (gate + post-login shell), full
      AnimationTimer/timeline audit (all gated on visibility), 2x screenshot-matrix memory
      soak; found + fixed the Staff screen null-child NPE and the login-gate particle idle burn

Parked items (documented, not bugs — candidates for a future run):

- [ ] Idle-cost library candidates: interactive-glass idle pause and beacon redraw budget
      (login gate ~26% / shell idle ~25% of one core, measured in Q5).
- [ ] `M3FunnelChart` monotonic-stage guard (the membership screen replaced its funnel with a
      plan-distribution bar chart because paid/active agreements are overlapping sets).
- [ ] 40dp text-field icon target (leading/trailing icon hit area below the 48dp minimum).
- [ ] Trainer-list day headers truncate at 1280 with 7 columns (Q4 residual, B10-adjacent).

### Documentation for the app

- [x] **Design spec** — `docs/UML.md`: §1 and §1b (13 domain entities and 11 enums) preserved unchanged; §2, §3, §4, §5, §6, §7, `com.gym.cli` descriptions, and business-rule enforcement updated (`DECISIONS.md` 77, 78).
- [x] **Entry-point doc** — `src/main/java/com/gym/README.md`: launcher classes (`MainApp`, `GymApp`, `M3Samples`, `cli.GymCliApp`) and Milestone 2 backend overview.
- [x] **Terminal workflow doc** — `src/main/java/com/gym/cli/README.md`: 13 pure-ASCII COMP 301 terminal classes and TA verification suite.
- [x] **Controller-layer doc** — `src/main/java/com/gym/controller/README.md`: the 20 screen controllers (`Screen` / `ScreenController`).
- [x] **Backend-layer & resource docs** — `model/`, `dao/`, `service/`, `util/`, `resources/db/`, `resources/fxml/` READMEs synced with Milestone 2 shipped files and `fb3486d`.
- [x] **Project docs** — `docs/README.md` (index), `docs/DOCS_STANDARD.md`, `docs/LEARNING_GUIDE.md`,
      `docs/BUILD_AND_RUN.md`, `docs/UML_TEAM.md`, root `README.md`, and `PLAN.md` updated (`TEST_READY.md` / `TEST_INFRA.md` marked archived).

Track per-owner progress in `docs/UML_TEAM.md` → "Who does what".

## Audit pass (Oct 2026) — spec alignment + bug sweep

Full-library audit (every m3fx-core token/theme file, every control package, all 19 screens) with
fixes verified against material-web tokens, material-color-utilities and m3.material.io:

- [x] Skin `dispose()` removes all registered listeners/bindings (buttons, icon buttons, chips,
      cards, progress indicators, calendar) — no more skin-replacement leaks
- [x] Ripple spec behavior: ink expands on press, fades on release (was fading while pressed)
- [x] Motion tokens: `emphasized()` = cubic-bezier(0.2,0,0,1); extra-long durations + standard
      accelerate/decelerate added; locked by `MotionTokensTest`
- [x] Linear progress: stop indicator + gaps, material-web indeterminate keyframes; circular:
      fixed 4dp stroke, MDC arc timing; wavy: Expressive tokens (3dp amplitude, 40/20dp wavelength)
- [x] Navigation controls keep one active destination; top app bar enforces variant heights;
      toolbar floating level 3
- [x] Sheets/dialogs/snackbar: exit animations, Esc-to-close, drag-to-dismiss (120px/0.6px·ms⁻¹),
      focus return on close; scrim dispatch fixed in OverlayLayer
- [x] Charts: negative/flat data safe (no NaN), spline overshoot clamped, data table sortable +
      page-local zebra striping, speed dial centered on FAB with stagger, stepper error state
- [x] Gym screens: no blank icons, no dead buttons, no empty tables, exclusive chip groups,
      dark-mode toggle reads correctly, hardcoded root widths removed, membership plans screen
      wired with telemetry funnel stages and searchable/filterable subscription ledger
- [x] Carousel (`M3Carousel`): fixed viewport clipping without bound-property mutations, dynamic
      auto-centering when items fit, hide prev/next buttons when non-overflowing, strict scroll clamping
- [x] `./gradlew test` green across m3fx-core, m3fx-controls and the app (incl. new
      MotionTokensTest, M3ButtonTest, M3SegmentedButtonTest, M3CarouselTest, expanded chart/data tests)

## Ship-readiness round (Nov 2026) — wave fixes verified

- [x] **Module exports** — `module-info.java` now exports `io.m3fx.controls.command`,
      `io.m3fx.controls.floorplan` and `io.m3fx.controls.workout` (previously used by the app while
      unexported).
- [x] **Public-API internal-type leak closed** — the library's public API no longer exposes
      `io.m3fx.controls.internal` types. The app's shell/gallery still *import* `MotionUtil` and
      `SpringAnimation` internally — the one documented exception (`DECISIONS.md` 69, controller
      README rule 25); screen controllers use public API only.
- [x] **Honest unknown-icon handling** — `M3Icon` renders a neutral ring placeholder for an unknown
      symbol name, announces `"unknown icon: <name>"` through the accessible text and logs one
      warning per distinct unknown name; it never throws and never shows a blank box.
- [x] **`MotionUtil.slideIn` is tracked** — in-flight motion cancels first, the animation is
      registered in the per-node tracker, and scene-exit cleanup resets transforms if the node
      leaves the scene mid-flight (`MotionUtil.java` ~114).
- [x] **`StateLayer` leak pattern fixed** — `unbind` removes the hover/pressed/focus listeners it
      registered and stops the running `FadeTransition`, so replaced skins stop leaking listeners.
- [x] **FAB disable propagation** — `M3FabMenu` mirrors `isDisable() || mainFab.isDisable()` onto
      the action FAB and gates its outside-click dismiss and actions on it.
- [x] **Icon-button accessible text** — `M3IconButton` sets a default accessible text so an icon
      button without an explicit label is still announced.
- [x] **M3 type-role CSS classes** — `m3fx.css` ships `.title-*` / `.body-*` / `.label-*` classes
      derived from `TypeScale`, used by the app FXMLs (≈100 uses across the screens).
- [x] **Test honesty + strict compile** — see the app section above.

## Known deliberate deviations / open items (documented, not bugs)

- [ ] Slider 16dp single track (JavaFX 21 `SliderSkin` has no separate fill node). This is the
      only open item left in this group.

### Verified shipped, previously listed here as open (Nov 30)

Each item below was re-checked in the code before being closed; they had shipped earlier and
the note was stale.

- [x] Drawer width: `M3NavigationDrawer` now sets min and pref width from the 360dp token
      (`DRAWER_WIDTH`). The app shell uses `M3NavigationRail` at 220dp, a different component.
- [x] `.headline-small/medium/large` are defined in `m3fx.css` next to the `.title-*` roles.
- [x] `module-info.java` exports `io.m3fx.controls.glass`.
- [x] `GLASS` / `GLASS_PROMINENT` buttons (`M3Button`), `CardVariant.GLASS` (`M3Card`) and the
      glass toolbar style are wired to `glass.css` classes at runtime.
- [x] Text-field icon hit areas are 48dp (`M3TextField.ICON_HIT_SIZE`), not 40dp.
- [x] Spring, duration and easing tokens verified against the androidx material3 token sources
      (VERSION 41.1.19) and pinned by `MotionTokensSpringPinTest`.
- [x] Charts repaint on a theme/seed change: all ten canvas charts attach `ChartThemeSupport`,
      which listens for the scene's `m3fx.theme` property and repaints (the B6 hook).
- [x] Placeholder sweep: no `TODO` / `FIXME` / "not implemented" stubs in `src/`, `m3fx-core` or
      `m3fx-controls`, and no empty `catch` blocks in the app sources. The only
      `UnsupportedOperationException` throws are the private constructors of the ported
      material-color-utilities classes, which is upstream parity, not a gap.
- [x] Roboto is bundled: `io/m3fx/fonts/Roboto-{Regular,Medium,Bold}.ttf` (Apache 2.0, licence
      alongside) and `M3Fonts.load()` registers all three, so the type scale no longer depends on
      a system font.

### Expressive size and shape scale (Dec 8)

- [x] `ButtonSize` / `ButtonShape` — the five Expressive button steps (32/40/56/96/136dp) with
      each step's icon size, side space, icon gap, label role, pressed corner and outlined border
      width, plus round and square shapes; `M3Button` exposes `size` and `buttonShape` and swaps
      a style class per step (`docs/SPEC_NOTES/button-sizes.md`).
- [x] `IconButtonSize` / `IconButtonShape` / `IconButtonWidth` — the same five steps for icon
      buttons, three widths (narrow/default/wide) whose side space sets the container width, and
      the 48dp touch target as a floor rather than a fixed size; `M3IconButton` sizes its
      container, focus ring, ripple clip and `M3Icon` graphic from the step.
- [x] Pressed shape — `:pressed` / `:key-armed` tighten the container to `PressedContainerShape`
      on both controls (instant, not spring-animated; recorded in the spec note).
- [x] `ButtonSizeCssTest` pins every size rule in `m3fx.css` (height, padding, icon gap, label
      size and face, round/square/pressed corner, outlined width, RTL face) to the enums, and
      `ButtonSizeTest` pins the enums to the androidx token table.
- [ ] Pressed-shape spring: the morph between resting and pressed radii is a frame switch, not an
      animated one.

### Expressive component coverage (Nov 30)

- [x] `M3LoadingIndicator` — morphing-shape indeterminate loader (`docs/SPEC_NOTES/loading-indicator.md`).
- [x] `M3ButtonGroup` — connected and standard button groups with owned selection
      (`docs/SPEC_NOTES/button-group.md`); `PressableControl` toggle-group sync is now
      re-entrancy safe.
- [x] `M3ActivityCalendar` — localized weekday labels with a measured gutter and a stats footer
      that wraps instead of truncating; RTL grid mirroring (Nov 30).
- [x] `M3FunnelChart` — conversion and step-conversion chips clamp to 0-100% on non-monotonic
      stage data.
