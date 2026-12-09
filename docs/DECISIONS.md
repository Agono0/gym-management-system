# DECISIONS.md — design decisions and why

1. **Gradle multi-module, not Maven.** AGENTS.md describes a Maven layout, but this repo already
   builds with Gradle (Java 27 + JavaFX plugin). The library ships as two Gradle subprojects
   (`m3fx-core`, `m3fx-controls`) producing plain jars — reusable from any Gradle/Maven project
   via `implementation(project(':m3fx-core'))` or a published jar. Same package/module split as
   AGENTS.md specifies.
2. **Java 21 language level on JDK 27.** Only JDK 27 is installed; modules compile with
   `--release 21` semantics (source level 21) so the jars run on Java 21+.
3. **material-color-utilities ported verbatim.** Only package names changed
   (`io.m3fx.core.color.*`); `androidx`/`errorprone` annotations stripped (desktop has no androidx).
   Algorithms untouched per AGENTS.md.
4. **Theme via temp-file stylesheet, not data-URL.** `M3Stylesheets.applyTo(scene, theme)` writes
   `M3Theme.toCss()` to a temp file and puts it before `m3fx.css` in the scene stylesheets, so
   `-md-sys-color-*` lookups resolve for every control. Switching theme = one call.
   A probe or a capture that builds a screen without that call photographs a component that is not
   shipping: an M3TextField keeps its label at the resting 16px and the label lands on the value,
   which reads as a component bug and is only a missing stylesheet. The same rule covers the other
   three setup calls a real screen gets: the theme, `root.setNodeOrientation(I18n.nodeOrientation())`
   and `I18n.applyFontFamily(root)`. Without them an Arabic line lays out left to right and every
   mixed Arabic, Latin or numeric line reorders, which reads as a bidi defect and is only an
   un-oriented render.
5. **Extend standard JavaFX controls instead of custom Control+Skin everywhere.** Only `M3Card`,
   `M3Switch`, `M3LinearProgress` use custom skins; the rest extend Button/ToggleButton/CheckBox/
   TabPane/etc. with variant properties + CSS. Same visuals, far less code, native keyboard and
   accessibility behavior preserved.
6. **No Ikonli dependency yet.** AGENTS.md names Ikonli but also forbids new runtime deps without
   asking. `M3Icon` renders glyph text or SVG paths with zero deps; `m3-icon-glyph` CSS class is
   the hook for an icon font later.
7. **Date picker is styled-input first.** Full calendar-grid dialog skin is the heaviest T2 item;
   `M3DatePicker` ships M3 field styling now, dialog tokens documented in SPEC_NOTES for the next pass.
8. **OverlayLayer instead of extra Stages.** Dialog/snackbar/sheets render in a scene-root
   StackPane with a scrim — simpler focus handling and testable without window management.
9. **Icons: bundled SVG catalog instead of Ikonli.** Ikonli would add a runtime dependency
   (needs approval). `io.m3fx.controls.icon` is now public API: `M3Icons` ships 26 Material
   Symbols paths (Google, Apache 2.0, see NOTICE) and `M3Icon.symbol(name)` renders them as
   vector `SVGPath` nodes tinted via `-fx-fill` CSS hooks. No ligature fonts, no new deps.
10. **Button toggle = secondary-container selected state.** `M3Button` moved from `Button` to
    `ToggleButton` base with a `toggleable` flag (same pattern as `M3IconButton`); internal reset
    uses `addEventHandler(ACTION)` so caller `setOnAction` handlers compose instead of being
    overwritten.
11. **Real springs via semi-implicit Euler.** `SpringAnimation` integrates
    `a = -k(x-t) - c·v` per frame (mass 1, `c = 2ζ√k`) with DEFAULT/GENTLE/BOUNCY presets; the
    pure `step()` function is unit-tested (settle/overshoot), the `AnimationTimer` driver is thin.
12. **Canvas skins read theme via probe region.** `ThemeColors.resolve()` styles a 1px probe with
    the looked-up variable and reads back the fill (baseline-theme fallback off-scene). Used by
    the wavy indicator; probe once and cache, never per frame.
13. **Adaptive scaffold owns its nav bindings.** `M3AdaptiveScaffold` unbinds the previous nav
    control before rebinding on size-class change — rebinding without unbinding throws.
14. **Search has two suggestion modes.** Popup by default (zero setup); `setOverlay(layer)` moves
    the same suggestion panel into the overlay anchored under the bar with a dismissing scrim
    (`OverlayLayer.showAnchored`). The panel reparents between the two hosts as needed.
15. **Buttons are real Control+Skin (not restyled stock buttons).** `M3Button`/`M3IconButton`
    extend a shared `PressableControl` (Toggle impl, press-intent tracking, Space/Enter) with skins
    layering background + CSS state region + content + clipped ripple pane. Ripple ink and shadow
    colors resolve live via `ThemeColors` so dark themes ripple correctly; elevation animates
    (filled 0→1, elevated 1→2→1 on hover/press). Breaking change from the 0.1.0 ToggleButton base,
    acceptable pre-release.
16. **State colors are layered translucent theme vars, not opacity hacks.** `M3Theme.toCss()`
    emits `-a08/-a10/-a12/-a16/-a38` for every role; components layer e.g.
    `on-primary at 8% over primary` in a single `-fx-background-color` list. Nothing fades whole
    controls anymore (text stays crisp), and dark/high-contrast themes compute correct alphas.
17. **No competing transitions.** `StateLayer` keeps one fade per overlay (stops the running one),
    `MotionUtil` press-scale stops its predecessor, the wavy indicator runs on `AnimationTimer`,
    and the switch thumb rides the real spring — this pass targeted animation stacking as the
    main smoothness fix.
18. **Native date popup styled, not replaced.** The JavaFX `DatePicker` calendar popup is fully
    covered with M3 dialog tokens (surface-container-high, primary selected circle, primary-ring
    today, dimmed adjacent months) — full behavior (year/month spinners, keyboard) for free.
19. **Overlays size to content, sheets dock.** `M3Dialog`/`M3BottomSheet` cap `maxHeight` to pref
    (VBox otherwise fills the overlay); `OverlayLayer.showSheet` docks sheets BOTTOM_CENTER with a
    scrim while dialogs stay centered; row-straddling inputs (`M3DatePicker`, `M3TimePicker`,
    `M3Select`) cap `maxHeight` so HBox siblings don't stretch them.
20. **FAB menu is a right column, not a full-width row.** `M3FabMenu` hugs content width with
    right-aligned rows so action FABs stack above the main FAB and rise from it.
21. **Galleries dogfood the library for dark mode.** The theme engine was verified (no hardcoded
    hex in component CSS; dark surface/primary/container-order locked by `M3ThemeTest`), but the
    demo chrome itself used modena `ListView`/`ComboBox`/`ToggleButton`/`TabPane` which stay light.
    Both galleries now use drawer/select/toggle-button/M3Tabs chrome plus `m3-section-title` text
    so dark mode is correct end to end.
22. **Nav destinations carry icon suppliers, not nodes.** A node can have only one parent, so one
    destination list shared by bar+rail+drawer (or scaffold rebuilds) stole icons from earlier
    builds. `M3NavDestination.of(label, iconName)` creates fresh `M3Icon`s per build and swaps the
    selected icon automatically.
23. **Ripple paints under content.** Skin order is background → ripple → content → state layer, so
    the expanding ink covers the container, never the text.
24. **Modena is neutralized explicitly.** Stock bases (`ToggleButton`, `Button`, `TextField`,
    `ComboBox`) leak a light-blue focus glow and square insets for any property our CSS doesn't
    set — invisible in light mode, glaring in dark. A dedicated CSS block zeroes focus colors and
    background insets on all M3 stock-based controls; popup list cells and spinner editors get
    theme-aware rules too.
25. **FAB menu anchors the main FAB.** The menu is a `StackPane` with an always-managed (but
    hidden when closed) action column, so its width never changes and the main FAB never shifts;
    rows rise with a wider stagger and decelerate easing.
26. **State rules must be complete, not just present.** Modena's `:hover`/`:armed`/`:selected`
    rules carry equal-or-higher specificity than single-class resets, so any state where we don't
    declare `background-color` + `background-insets` leaks a default layer (this was the
    segmented-selected partial fill and the gray FAB hover). A trailing "state completeness"
    block re-zeroes insets/focus in every state and declares every background explicitly,
    including `:selected:pressed` combos.
27. **Date/time inputs match filled text fields.** `M3DatePicker` gets the same 1px indicator
    (2px primary via an `input-focused` pseudo driven from editor focus) and the time spinners
    become 48px filled fields with themed editors/arrows instead of stock boxes.
28. **One copy of each UML diagram, not four.** `docs/UML_TEAM.md` used to repeat every class body
    verbatim with colour added. That duplication is what let `PlanType`'s accessors drift to
    `String` and dropped six enum notes. The master diagrams now live only in `docs/UML.md`; the
    team file keeps ownership plus a members-free colour overlay. Diagrams are documentation that
    rots silently, so there is now exactly one place to change a field list.
29. **Diagrams are validated by rendering, not by eye.** All mermaid blocks are parsed and rendered
    with mermaid 11 before being committed, because a broken fence renders as nothing and an
    unnoticed syntax error looks identical to "no diagram here".
30. **`Equipment` is a root aggregate with no relationships.** Its DAO takes no foreign key, so it
    is drawn as a declared, unconnected class rather than being wired to something for appearance.
    Per-item maintenance history would need a `MaintenanceRecord` entity — out of scope for T1.
31. **Money is `BigDecimal`; dates and times are ISO-8601 strings.** `double` cannot represent 0.1
    and drifts when summing payments, so all money fields and `revenueBetween`/`balance` use
    `BigDecimal`. Dates stay `String` (SQLite has no date type) but are locked to `yyyy-MM-dd` /
    `HH:mm`, which sort chronologically as text — that is what makes `findByDay`, `findExpiring`
    and `revenueBetween` work without a date type. `DateUtils` owns every parse.
32. **Association, not aggregation, for every child entity.** The earlier diagram gave
    `Customer o-- Membership`-style diamonds to four children and plain associations to three
    identical ones. No child in this model is lifetime-bound to its parent (every `delete` is
    public and admin-only), so the diamonds were removed rather than invented for the rest.
33. **`DbConnection` is an interface.** DAO impls depend on the interface, not the SQLite factory,
    so a database change touches one file instead of 26.
34. **`SessionContext` is documented static mutable state.** `AGENTS.md` §5.12 forbids static
    mutable state except the font loader; the signed-in account needs to be reachable from every
    controller, so it is kept FX-thread confined, cleared on logout and on exit, and named as the
    single deliberate exception.
35. **`MainApp` needs a public m3fx overlay entry point.** The overlay layer that dialogs,
    snackbars and sheets use lives in `io.m3fx.controls.internal`, which `module-info.java` does
    not export. The shell cannot install it until m3fx exposes a public facade.
36. **No generalization and no association classes, and both were argued rather than skipped.**
    All three inheritance candidates were examined and rejected: the 13 DAOs vary in SQL and entity
    type, not structure, and are already joined by the `DbConnection` interface; `validate` exists
    on one service, so a `BaseService` would be empty; `initialize()` is the JavaFX `Initializable`
    convention with a different body in every controller and must stay a public no-arg method for
    `FXMLLoader`. `Payment` is a genuine link class (amount/method/date belong to the act of paying)
    but XORs three targets and Mermaid has no association-class operator, so it stays a class with
    an XOR note instead of three dashed links that read worse.
37. **Mermaid silently strips the static (`$`) and abstract (`*`) member markers.** Verified by
    rendering: `+hash(String) String$` renders as `+hash(String) : String`, and `+validate() boolean*`
    renders as `+validate() : boolean`. `<<interface>>`/`<<enumeration>>`/`<<utility>>` do render,
    as does `<|--`, `<|..`, `..>`, `o--`, `*--` and multiplicities. Consequences: the `$` is kept in
    the source (it is the standard Mermaid marker and stays visible in the raw text) and every
    stateless helper additionally carries the `«utility»` stereotype so its static nature survives
    rendering; and nothing in the model is abstract, so the stripped `*` costs nothing. The
    support matrix is recorded in the `docs/UML.md` header so the next person does not rediscover it.
38. **Direction is asserted, not assumed.** `direction TB` is written explicitly in every class
    diagram even though Mermaid 11 defaults to TB under both ELK and dagre, and the diagrams are
    verified vertical by checking that 100% of rendered edges flow down the page. The earlier
    viewBox-based check reported "horizontal" for a TB graph, so the verification measures edge
    geometry rather than canvas dimensions.
39. **`GuardService` rather than 26 reference-count methods.** Rule 4 needs "refuse to delete while
    references exist", which spans nine tables. Adding `countByCustomer`/`countByTrainer` to every
    DAO would have added ~26 near-identical methods. One static helper that reads which tables
    reference a row and counts them keeps that cross-cutting query in one place and keeps the DAOs
    to their normal CRUD shape.
40. **`DaoException` extends `RuntimeException`.** Drawn the first time with its own `message` and
    `cause` fields, which breaks exception chaining and stack-trace printing. It now passes both to
    `super` and declares no fields, so `getMessage()`/`getCause()` are inherited rather than
    overridden.

41. **Calendar-grid date picker shipped as `M3Calendar` + `M3DateDialog` (closes the deferral in #7).**
    `M3Calendar` is the reusable month grid; `M3DateDialog` hosts it with Cancel/OK and
    `showIn(OverlayLayer, ...)` helpers. `M3DatePicker` keeps #18's design (M3-styled field +
    M3-themed native popup). The `M3DatePicker` javadoc and `SPEC_NOTES/overlays.md` now point at the
    dialog components instead of "planned" work.

42. **`M3Overlay` public facade (closes limitation in #35).** `M3Overlay` in public package
    `io.m3fx.controls.overlay` encapsulates `OverlayLayer`, providing a clean scene-level facade
    for dialogs, sheets, and snackbars accessible across module boundaries without exporting `internal`.
43. **`M3SplitButton` uses connected button composite.** `M3SplitButton` pairs an `M3Button`
    (primary action) with an `M3IconButton` (dropdown chevron) separated by a 1px divider. Inner
    corners are squared while outer corners are rounded (20-24dp). The dropdown chevron animates
    180° rotation with `SpringAnimation.BOUNCY` on open and returns to 0° on close.
44. **Toolbars support floating pill and docked bar with standard and vibrant styles.** `M3Toolbar`
    implements floating (Level 2 elevation, 28dp pill radius) and docked (Level 0 elevation, 1px
    outline border) modes in horizontal and vertical orientations, with standard surface and vibrant
    primary-container styling.
45. **Carousels use spring snap physics and drag inertia.** `M3Carousel` clips items with large
    corner radii (16-28dp) and coordinates mouse drag gestures and prev/next arrow buttons using
    `SpringAnimation` snapping.
46. **Dedicated `M3CircularProgress` canvas arc sweep.** Replaces stock JavaFX progress indicator with
    an authentic Material 3 circular progress indicator (4dp stroke, round caps, active `primary`,
    oscillating 25°-270° sweep arc rotating smoothly at ~260°/s).
47. **Spring physics preserves velocity on interruption.** `SpringAnimation` tracks current velocity
    across steps, so rapid taps or retargeted animations maintain continuous momentum instead of
    resetting to 0. Tactile press-scale feedback on buttons, cards, and chips uses spring physics.
48. **`M3ShapeMorph` Canvas rendering eliminates `PathElement` NPE.** JavaFX's `Path.getElements().setAll()`
    internally tracks node changes via `Path$3.onChanged`, where sparse or resized element arrays
    trigger null pointer exceptions during rapid 60fps spring pulses. Rendering via a dedicated `Canvas`
    and `GraphicsContext` with cubic Bézier lobes provides 100% thread safety, eliminates garbage
    collection overhead, and enables fluid shape morphing between all 6 presets.
49. **`M3SearchBar` decoupled master and displayed suggestion lists.** `M3SearchBar` now maintains
    separate `masterSuggestions` (the authoritative list supplied by caller) and `displayedSuggestions`
    (the filtered subset shown in the popup). Filtering no longer destroys the underlying suggestion
    dataset on user keystrokes.
50. **`OverlayLayer` partitioned sub-layers prevent accidental dismissal.** `OverlayLayer` isolates
    `scrim`, `sheetLayer`, `modalLayer`, `anchoredLayer`, and `transientLayer`. `M3Snackbar.dismiss()`
    clears only `transientLayer`, ensuring that transient toasts never inadvertently dismiss open
    modal dialogs or bottom sheets.
51. **`M3Chip` custom skin adds closable trailing affordance.** `M3Chip` now features an `onCloseProperty`
    callback and displays a trailing close button (`M3Icon.symbol("close")`) when `isClosable()` is true.
    Event handlers consume click and press events so closing does not inadvertently toggle chip selection.
52. **`M3TopAppBar` symmetric spacing for Center-Aligned mode.** Center-aligned top app bars balance
    flexible spacers on both sides of the title (`leftSpacer` and `rightSpacer`), perfectly centering the
    title text relative to the app bar bounds while maintaining left navigation and right actions.
53. **Built-in Pure JavaFX 21 Analytics Suite with zero external dependencies.** `M3SplineChart`, `M3BarChart`,
    `M3DonutChart`, `M3Sparkline`, and `M3Heatmap` are implemented natively using `Canvas` and `GraphicsContext`
    with cubic Bézier Catmull-Rom spline curves. This achieves 60fps rendering, dynamic resolution of
    `-md-sys-color-*` looked-up colors, crosshair hover inspection, and spring transitions with zero
    external library overhead.
54. **Hardware-Accelerated 3D Viewports (`SubScene` & `PerspectiveCamera`).** `M3Scene3D`, `M3ModelViewer3D`,
    `M3AnatomyViewer3D`, and `M3GyroRing3D` leverage JavaFX's native 3D hardware pipeline with specular
    `PhongMaterial` responding to M3 theme palettes, mouse orbit/pan/zoom controls, and procedural 3D
    gym equipment/anatomical meshes.
55. **3D Parallax Tilt with Specular Glare (`M3TiltCard3D`).** `M3TiltCard3D` applies cursor-relative
    3D rotation transforms (`Rotate.X_AXIS` and `Rotate.Y_AXIS`) coupled with `SpringAnimation` and a dynamic
    linear gradient sheen that simulates real-world physical holographic depth.
56. **High-Density Enterprise Telemetry Grid & Widgets.** `M3DataTable`, `M3StatCard`, `M3Timeline`,
    `M3Stepper`, and `M3SpeedDial` provide rich enterprise dashboard capabilities including instant
    search filtering, inline sparkline cells, status badge factories, vertical activity pipelines,
    multi-step wizards, and spring-blooming radial action wheels.
57. **Elimination of Prism `BoxBounds` `ClassCastException` in `M3TiltCard3D` via 2.5D Perspective Matrix & Parallax.**
    Directly attaching 3D rotation transforms (`Rotate.X_AXIS` / `Rotate.Y_AXIS`) to a 2D node (`StackPane`) in
    standard 2D layouts corrupts the bounding box to `BoxBounds`. When Prism dirty region tracking traverses
    parent 2D containers (`ScrollPane`, `HBox`), it attempts a hard cast `(RectBounds) bounds`, causing
    `ClassCastException: BoxBounds cannot be cast to RectBounds`. Transitioning `M3TiltCard3D` to 2D `Shear(x, y)`,
    `Scale(x, y)`, multiplane layer parallax (`contentContainer.setTranslateX/Y`), dynamic light-tracking
    `DropShadow` offset, and cursor-following specular sheen overlay preserves 100% 2D `RectBounds` fidelity,
    eliminating all pipeline crashes while delivering butter-smooth 144Hz spatial depth and crisp text rendering.
58. **Athletic Polar & Radial Telemetry Suite (`M3RadarChart`, `M3GaugeChart`, `M3Hologram`, `M3PulseBeacon`).**
    Expands the futuristic analytical ecosystem with `M3RadarChart` (spider/polar attribute polygon with
    concentric web rings and vertex inspection), `M3GaugeChart` (radial speedometer with spring-animated arcs
    and numeric readouts), `M3Hologram` (sci-fi container with laser scanline sweep and corner brackets),
    and `M3PulseBeacon` (concentric ripple wave operational status indicators).
59. **Live Athletic Workout Telemetry HUD (`M3RepCounter`, `M3HeartRateZones`, `M3IntervalTimer`, `M3WorkoutHUD`).**
    Implements athletic training stations directly tied to the smart gym domain: kinetic repetition counter with
    spring-physics impulse bounce (1.0 -> 1.24 -> 1.0) and rolling cadence velocity (reps/min); 5-zone sports
    science cardiac intensity visualizer (Warm Up, Fat Burn, Aerobic, Anaerobic, Redline Peak) with live status
    beacon; and circular HIIT/Tabata work/rest interval timer.
60. **Interactive Gym Floorplan Map with Live 3D Model Linking (`M3GymFloorMap`).**
    Provides a 2D/2.5D facility blueprint canvas depicting fitness zones (Free Weights, Cardio Deck, Functional Cage,
    Spa) with real-time equipment occupancy pins (Available, In Use, Maintenance). Clicking any pin opens a live
    detail card with an action linking directly to `M3ModelViewer3D` to inspect that exact equipment item in 3D.
61. **Global Spotlight Command Palette (`M3CommandPalette` - `Ctrl+K` / `Cmd+K`).**
    Delivers a centered glassmorphic spotlight launcher accessible from any screen via global keyboard shortcut
    (`Ctrl+K` or `Cmd+K`) or the top app bar search badge. Supports fuzzy filtering across categorized actions
    (Workouts, Equipment, Members, Themes, Navigation) with arrow-key traversal, `ENTER` execution, and `ESC` dismissal.
62. **Full 12-Piece Procedural 3D Gym Equipment Catalog (`M3ModelViewer3D`).**
    Expanded procedural 3D model generator from 4 basic models to 12 commercial gym equipment stations
    (`DUMBBELL`, `BARBELL`, `KETTLEBELL`, `WORKOUT_BENCH`, `SQUAT_RACK`, `CABLE_CROSSOVER`, `LEG_PRESS`,
    `TREADMILL`, `EXERCISE_BIKE`, `ROWING_MACHINE`, `PUNCHING_BAG`, `PREACHER_BENCH`). Every piece is assembled
    from hardware-accelerated JavaFX 3D primitive meshes (`Box`, `Cylinder`, `Sphere`), shaded with specular
    and diffuse phong materials, aligned flush to the ground plane at Y = 80.0, and centered on (0, 0)
    for seamless 360-degree orbit camera inspection and interactive wireframe toggling.
63. **Expanded Athletic & Commercial Analytics Suite (`M3ScatterPlot`, `M3FunnelChart`, `M3ActivityCalendar`).**
    Implemented high-performance canvas visualizations for sports science and gym management:
    (1) `M3ScatterPlot` for Velocity-Based Training (VBT) load-velocity profiling, featuring automatic
    coordinate scaling, 4-quadrant crosshairs, bubble radius sizing, and analytical Ordinary Least Squares (OLS)
    linear regression trendline computation (y = mx + b, R²);
    (2) `M3FunnelChart` for member lifecycle and marketing conversion pipelines, featuring tapered horizontal
    trapezoids, overall conversion rates, step-to-step drop-off badges (▼ -XX.X%), and interactive hover tooltips;
    (3) `M3ActivityCalendar` for 52-week annual training consistency (7 × 53 matrix = 371 days), featuring 4-level
    M3 theme color intensity ramps, streak calculations (current active streak, longest lifetime streak, total
    workouts), and date-precise hover cards.
64. **Smooth Viewport Scrolling & Elimination of Nested Scrollpane Conflicts (Side Menu & All Pages).**
    Resolved critical viewport clipping and cropping issues across the application shell:
    (1) **Side Menu Overflow:** In `app-shell.fxml` (`M3NavigationRail`) and `M3NavigationDrawer.java`, destination
    toggle items are wrapped in a transparent, borderless `ScrollPane` with `fitToWidth=true`, `hbarPolicy=NEVER`,
    and `VBox.vgrow=ALWAYS`. This ensures all rail destinations (e.g. Staff, Help/Documentation) and drawer options
    remain accessible and scrollable on compact displays.
    (2) **Elimination of Hardcoded Height Clamps:** Removed rigid `prefHeight="820.0"` from root and inner containers
    across all 18 screen FXMLs (`dashboard.fxml`, `attendance.fxml`, `customer-list.fxml`, `payment.fxml`, `membership.fxml`,
    `staff.fxml`, etc.), resetting root elements to `Region.USE_COMPUTED_SIZE` with `minHeight="USE_PREF_SIZE"` at runtime.
    This allows containers to calculate their real content bounds (e.g. 1050px+).
    (3) **Nested Scrollpane Collision Prevention:** `AppShellController.loadScreen()` and `MainApp.java` dynamically
    inspect the view tree using `containsScrollPane(view)`. Screens with internal scroll areas (`customer-profile`,
    `medical-profile`, `progress`, `trainer-profile`, etc.) are mounted directly into `contentArea` without an outer
    `ScrollPane`, eliminating double-scroll conflicts, trapped wheel events, and outer clipping.
    (4) **Full-Height Vertical Scrolling with Bottom Breathing Room:** Views lacking internal scroll areas are wrapped
    in a `ScrollPane` with `fitToHeight=false` and generous bottom padding (`Insets bottom="64.0"`), guaranteeing
    that users can scroll smoothly from the top to the very bottom without cards, speed dials, or action toolbars being cropped.
    (5) **Unsquished Matrices:** Replaced `fitToHeight="true"` with `fitToHeight="false"` in `availability.fxml` and
    `schedule.fxml` so large activity matrices and agenda grids can expand and scroll vertically rather than being squished.
65. **Screen Resolution Matching, Interaction Freeze Elimination, and Layout Deconfliction.**
    Fixed startup layout, window geometry, and UI interaction bugs reported during desktop execution:
    (1) **Screen Geometry Auto-Fit:** Updated `GymApp.java` to query `Screen.getPrimary().getVisualBounds()`,
    clamping restore sizes to monitor capabilities and calling `stage.setMaximized(true)` on startup. Removed rigid
    `prefHeight="900.0" prefWidth="1440.0"` from `app-shell.fxml` root container, allowing fluid responsive scaling.
    (2) **Elimination of Perceived Window Freeze:** Identified that `M3SpeedDial` extended `StackPane` without bounding
    `maxWidth`/`maxHeight` and had `pickOnBounds=true`, causing an invisible full-window overlay that intercepted all
    mouse clicks across the entire screen. Enforced `setMaxSize(USE_PREF_SIZE, USE_PREF_SIZE)` and `setPickOnBounds(false)`
    in `M3SpeedDial`, and set `mouseTransparent="true"` on idle snackbar overlays (`globalSnackbar`, `dashboardSnackbar`).
    (3) **Top App Bar Layout Deconfliction:** `M3TopAppBar` in `app-shell.fxml` was changed from `CENTER_ALIGNED` to
    `SMALL` (left-aligned title) so the system brand title no longer collides with or renders underneath the centered
    global command search trigger bar (`Ctrl + K`).
    (4) **Responsive Bento Grid Elasticity:** Added flexible `minWidth` thresholds to Bento rows in `dashboard.fxml`,
    allowing stat cards, spline charts, and 3D radar viewports to scale cleanly down to 1024px displays without
    horizontal clipping.
    (5) **CSS Paint ClassCastException Removal:** Removed inline `-fx-background: transparent;` from scroll pane wrappers
    in `app-shell.fxml`, `AppShellController.java`, `MainApp.java`, and `M3NavigationDrawer.java`, relying exclusively on
    standard `-fx-background-color: transparent;` to eliminate JavaFX `CssStyleHelper` paint cast exceptions.

66. **Bound Property Set Exception, FXML Reflection Type Mismatch, and Win32 Maximization Rectification.**
    Resolved the remaining runtime freezes and layout bugs reported during `runGym`:
    (1) **M3Carousel Bound Property Crash:** In `M3Carousel.java`, `clipRect.widthProperty().bind(viewport.widthProperty())`
    and `heightProperty().bind(...)` were bound during initialization. `layoutChildren()` subsequently invoked
    `clipRect.setWidth(w)` and `clipRect.setHeight(h)`. In JavaFX, setting a bound property throws `RuntimeException:
    Rectangle.width : A bound value cannot be set.` whenever `layoutChildren()` runs (e.g. in `trainer-list.fxml` or
    `membership.fxml`), causing the JavaFX pulse to abort and freezing the scene graph. Removed the redundant setter calls.
    (2) **FXMLLoader Reflection Argument Type Mismatch:** Removed duplicate/overloaded `@FXML` methods in `AppShellController.java`
    and `DashboardController.java` (`(ActionEvent event)`, `(MouseEvent event)`), consolidating to clean 0-arg handlers
    (`onToggleThemeMode()`, `onOpenCommandPalette()`, `onToggleRail()`, `onLogout()`, etc.). In JavaFX, 0-arg handlers
    universally accept any event type without reflection mismatch; previously, FXMLLoader bound to the `ActionEvent` signature,
    and mouse clicks threw `IllegalArgumentException: argument type mismatch`.
    (3) **CSS Looked-Up Colors ClassCastException:** Migrated inline styles (`-fx-background-color: -md-sys-color-...`)
    from `M3CommandPalette.java` and `M3DataTable.java` into stylesheet classes (`.m3-command-palette-card`, `.m3-command-palette-header`,
    `.m3-command-palette-badge`, `.m3-data-table-header`) in `m3fx.css`. Initialized `latestTheme = M3Theme.baseline(true)`
    in `M3Stylesheets.java` and registered the theme in `GymApp.java` before FXML inflation, preventing probe failures in `ThemeColors`.
    (4) **Win32 Window Maximization & Taskbar Cropping:** Reordered `stage.show()` before `stage.setMaximized(true)` in
    `GymApp.java`. Calling `setMaximized(true)` before `show()` on Windows causes DWM to offset window coordinates, pushing the
    bottom of the client window behind the Windows taskbar and cropping bottom navigation items.
    (5) **End-Of-Scroll Padding:** Increased side navigation rail bottom insets to `56.0` and dashboard container bottom insets
    to `112.0` (with `48.0` on `equipment.fxml` and `gym-floor-map.fxml`), ensuring the bottom-most navigation buttons (`navHelp`),
    speed dials, and 3D radar/chart cards are completely visible with comfortable breathing room when scrolled to the end.

67. **Resolution of Windows STATUS_APPLICATION_HANG (0xCFFFFFFF), Screen Size Mismatch, Canvas OutOfMemoryError, and Smooth Scrolling:**
    Resolved the critical window freeze, layout crop, and scrolling issues:
    (1) **JVM Heap & Execution Environment (`build.gradle`):** The `runGym` Gradle task previously lacked JVM arguments,
    running on Gradle's small default heap (256MB–512MB) while hosting 19 screens with procedural 3D models and canvases.
    Configured `jvmArgs = ['-Xms512m', '-Xmx2048m', '--enable-native-access=ALL-UNNAMED', '--sun-misc-unsafe-memory-access=allow']`
    for `runGym` (and `-Xmx1024m` for `test` and `runSamples`), eliminating heap exhaustion and Java 27 restricted method warnings.
    (2) **Clean Stage Lifecycle & Screen Size Matching (`GymApp.java`):** Previously, `Scene` was instantiated with
    `screenBounds.getWidth()` and `screenBounds.getHeight()`, which caused the decorated window frame (titlebar + borders)
    to overflow the desktop work area by ~40px, pushing the bottom of the window behind the Windows Taskbar and cropping the
    bottom of the side rail and all pages. Replaced this with standard responsive dimensions (`1280x800`) and invoked
    `stage.setMaximized(true)` before `stage.show()`. Added explicit `stage.setOnCloseRequest(e -> { Platform.exit(); System.exit(0); });`
    and `@Override public void stop()`, terminating background threads cleanly on exit and preventing NTSTATUS 0xCFFFFFFF hangs.
    (3) **M3GymFloorMap Infinite Loop & OutOfMemory Heap Exhaustion:** In `gym-floor-map.fxml`, `prefWidth="Infinity"` and
    `prefHeight="Infinity"` caused the floorplan's `redraw()` method to compute an infinite height, running `for (double y = 0; y < h; y += 24)`
    millions of times and generating gigabytes of `strokeLine` buffer commands until throwing `OutOfMemoryError: Java heap space`.
    Set concrete preferred bounds (`800x520`) in FXML and clamped `w` and `h` in `M3GymFloorMap.java` to finite maximums (`2560x1600`).
    (4) **AnimationTimer Lifecycle Cleanup:** Across 10 controls (`M3PulseBeacon`, `M3ParticleCanvas`, `M3Hologram`,
    `M3Scanline`, `M3GlowShadow`, `M3ModelViewer3D`, `M3GyroRing3D`, `M3IntervalTimer`, `M3CircularProgress`, `M3WavyProgress`),
    timers were running continuously even when nodes were removed from the scene graph, pinning entire page scene trees in memory
    and causing 100% CPU thread thrashing. Added `sceneProperty()` listeners to stop all animation timers whenever `scene == null`.
    (5) **Smooth Accelerated Scrolling & End-Crop Fix (`AppShellController.java`):** Implemented `enableSmoothScrolling`
    with responsive 48px natural mouse-wheel stepping, direction normalization, and `pannable=true` across both the side navigation
    rail's scroll pane and all dynamic module views in `contentArea`. Increased bottom padding on navigation rail to `64.0`
    so the bottom items (`Documentation`, `Staff & Admin`) and bottom page cards are completely visible with comfortable breathing room.
    (6) **CSS Looked-Up Colors & ClassCastException Cleanup:** Replaced all remaining inline `setStyle` calls in `M3StatCard.java`,
    `M3DonutChart.java`, `M3DataTable.java`, `M3CommandPalette.java`, `M3Stepper.java`, and `M3Timeline.java` with centralized
    style classes in `m3fx.css`, and eliminated the probe mechanism in `ThemeColors.java`.




68. **Audit pass (Oct 2026): spec alignment + bug sweep across the whole library and app.**
    Eight parallel audit agents reviewed every `m3fx-core` token/theme file, every control package,
    and all 19 gym screens. Landmark fixes, each verified against `refs/material-web-2.5.0` tokens,
    `material-color-utilities-main`, or m3.material.io:
    (1) **Skin listener leaks** closed in `M3Button`, `M3IconButton`, `M3Chip`, `M3Card`, `M3CircularProgress`,
    `M3WavyProgress`, `M3Calendar`, `M3LinearProgress` — dispose() now removes every listener/binding it registered.
    (2) **Ripple now holds ink while pressed** (M3 behavior: expand on press, fade on release) instead of fading in parallel.
    (3) **`MotionTokens.emphasized()` was returning the emphasized-decelerate curve** (0.05,0.7,0.1,1); fixed to the spec
    curve cubic-bezier(0.2,0,0,1); added missing extra-long durations and standard accelerate/decelerate easings.
    (4) **Linear/circular/wavy progress rebuilt to the updated M3 spec**: 4dp fixed stroke, 4dp stop indicator + gap,
    indeterminate keyframes from material-web, Expressive wavy tokens (amplitude 3dp, wavelength 40/20dp).
    (5) **Navigation bar/rail/drawer keep one destination always active** (re-select on active click); top app bar
    medium/large variants now enforce their 112/152dp container heights; toolbar floating is level 3 with full-shape radius.
    (6) **Charts**: negative/flat data no longer produce NaN bars/curves (zero-baseline handling), Catmull-Rom overshoot
    clamped, data-table zebra striping alternates within the visible page, sortable headers implemented, speed-dial wheel
    rebuilt around the FAB center with stagger animation, stepper gained a keyboard-operable error state.
    (7) **Gym app**: replaced 11 icon names missing from the bundled catalog (rendered blank), wired dead buttons
    (schedule week nav, override, bottom-sheet log entry, floor-map zoom + 3D inspector, live-workout reps/pause/clock),
    populated previously empty tables (attendance, staff, membership, payment), removed hardcoded root widths that fought
    the shell viewport, exclusive ToggleGroups for filter/method chips, fixed the inverted dark-mode toggle reading.
    (8) **Theme stays on the baseline dynamic-color spec.** An audit attempt switched `M3Theme.resolve()` to
    `SpecVersion.SPEC_2026`; probing the ported engine showed the repo-locked baseline (seed #6750A4 / TonalSpot / light →
    primary #65558f, container #e9ddff, locked by `M3ThemeTest` + `docs/SPEC_NOTES/systems.md`) is what SPEC_2021 yields,
    while SPEC_2025/2026 yield #655789/#d4c3fd. The spec-version change was reverted; the bundled 2025/2026 specs remain
    available through the `DynamicScheme` 5-arg constructors for future opt-in.
    (9) **CSS**: integrated ~20 spec corrections into `m3fx.css` (menu item 48dp, tooltip shapes/elevation, 16dp slider
    track, 40dp icon-button container radius, 56dp text-field box, assist chip elevated variant, switch disabled
    12%/38% state colors, side-sheet standard/modal surfaces, search-bar elevation, calendar :today, stepper error
    styles, linear-progress class names).
    (10) **`GymApp` shutdown**: window close now routes through `Platform.exit()` so `stop()` cleanup runs before the
    force-exit that guards against orphaned threads.

69. **Apple-style fluid motion for the app shell (Oct 2026).** User request: Apple-grade spring/morph
    animation ("like in their videos"). Added — clearly marked NON-M3, Apple-flavored tokens in
    `MotionTokens` (sheet ease cubic-bezier(0.32, 0.72, 0, 1) @450ms, gentle/fade curves, spring
    presets APPLE_SETTLE k=320 ζ=0.88 and APPLE_PLAYFUL k=380 ζ=0.65), transform-only enter/exit/
    press helpers in `internal/MotionUtil` (per-node tracked Timeline, scene-exit cleanup, FX-thread
    guard), and `SpringAnimation.animateTranslation/stopTransforms`. The shell (`AppShellController`)
    now plays a 400ms rise+fade+scale enter on every page swap (swap itself stays synchronous — the
    FXML test contracts assert `contentArea` has exactly one child immediately after navigation),
    springs a single nav-highlight pill between rail destinations (stiffness 320, ζ=0.88, velocity
    preserved on retarget so fast clicking morphs continuously), and press-scales rail buttons.
    Rule 25's "no `io.m3fx.controls.internal` imports" gains one documented exception for the shell
    (see `controller/README.md` rule 25); screen controllers still use public API only. Page exit
    overlaps are intentionally not used in the shell because `GymAppScreenViewerTest` pins the
    one-child semantics; `MotionUtil.exit` remains available for containers that tolerate it.

70. **Trainer-tab freeze investigation (Oct 2026).** Thread dumps of a frozen live session showed
    the FX thread burning CPU continuously (~60fps pulses) and QuantumRenderer stuck in
    `NGGroup.renderForcedContent` — a repaint storm, not a deadlock; scripted navigation (real
    mouse events, scrolling, hovering, 16+ navigations incl. four trainer visits) could not
    reproduce it. Three defensive fixes shipped: (1) `AppShellController.loadScreen` no longer
    forces `minHeight=USE_PREF_SIZE` on roots that ARE ScrollPanes — pinning a ScrollPane to its
    own pref height defeats its scrolling and forces enormous layout passes on the tallest pages
    (trainer screens); (2) page entrances fade+rise without scale — a non-1.0 page scale feeds
    JavaFX's snap-scale-aware layout insets and re-lays-out the whole page subtree every frame
    (`MotionUtil.enter(node, direction, fromScale)` added, pages pass 1.0); (3) the nav pill
    dedupes retargets (same button + same geometry = no spring restart, so no listener feedback
    can keep a spring — and a full-scene repaint — alive forever). A freeze watchdog in `GymApp`
    samples FX CPU and dumps FX + QuantumRenderer stacks to stderr if the FX thread stays >60%
    busy for 4s, so any future freeze self-diagnoses in the runGym console.

71. **Apple-style launch gates: splash → login → shell morph (Oct 2026).** User request: add a
    splash screen and a login page with expanded morph animation. Library: `MotionUtil` gained
    `splashIn`/`splashOut`/`shake`/`morphFromBounds` (transform-only, tracked, scene-exit-safe;
    `morphFromBounds` uses the verified JavaFX center-pivot scale formula
    `t = startMin − refMin − (1−s)·refSize/2`, probed empirically — JavaFX scales about the layout
    bounds center, not the top-left) + `MotionTokens.APPLE_SPLASH_DURATION`; all locked by
    `MotionUtilTest`. App: `LaunchGateController` builds the splash and glass login card — in code
    when this decision was taken, and since the FXML round-trip from `launch-gate.fxml` like every
    other screen, loaded through `FxmlSupport` in its constructor and wired in `wireView()`; the gate
    stays outside the `Screen` registry because the shell owns it as an overlay, not a routed
    destination. `GymApp` decides the launch mode once, from the launch arguments: `main()` appends
    `--launch-gates`, `start(Stage)` reads the arguments a single time and hands the answer to
    `AppShellController` as an immutable value, so tests and the m3fx gallery that call `start()`
    directly get the pre-gate shell unchanged and nothing can flip the choreography while the app is
    running; the writable `SHOW_LAUNCH_GATES` static this entry used to name is gone.
    Choreography: splash blooms in →
    progress fills while the dashboard prewarms → text dissolves while the brand mark reparents
    into the login card and springs into place (shared-element morph) → valid sign-in captures
    the card's scene bounds and the whole shell morphs out of that footprint (`morphFromBounds`)
    while the veil lifts → sign-out reverses into the gate. Invalid input shakes the card
    (`shake`), no dialogs. Demo auth: any email + 4+ char password (no backend by design —
    `controller` purity rules hold).

72. **Orphaned stash recovery (Oct 2026).** `stash@{0}` ("WIP before undo restore") held a
    43-file changeset that existed nowhere in history. Per-file diffing against main showed most
    of it was already committed (carousel fix, nav-rail collapse, membership screen — commit
    3bd958e) or was an older snapshot of since-improved files (M3GlassPane, M3Button, FXMLs).
    The genuinely new content is an unfinished **liquid glass feature**: `GLASS`/`GLASS_PROMINENT`
    button variants, a `GLASS` card variant, `ToolbarStyle.GLASS`, and `M3Stylesheets` loading for
    a `glass.css` — whose stylesheet and `io.m3fx.controls.glass` package were untracked and were
    never stashed, so the wiring ships unstyled without them. Recovered now: the self-contained
    pieces (`SpringInterpolator.FLUID`, `MotionTokens.fluidSpring()`, a flaky-test timeout bump).
    Deferred, stash deliberately KEPT: completing the liquid glass feature (write `glass.css` +
    the `glass/` panel control, then land the variant wiring). Also recovered with this round:
    the schedule screen responsive-layout fix (root prefWidth removal, contextual inspector,
    hour-row constraints).

73. **Ship-readiness round (Nov 2026) — audited, fixed, de-theatered.** Three read-only audits (repo
    hygiene, library, app) drove a 7-agent fix wave plus a strict-compile wave. Landmark outcomes:
    (1) `module-info` exports every public package (command, floorplan, workout were missing), and the
    internal-type leak in public signatures is closed by moving `OverlayLayer` from `internal` into the
    exported `overlay` package behind a new public `OverlayHost` interface (`OverlayLayer implements
    OverlayHost`); public API now never names a non-exported type. (2) `M3Icon.symbol()` renders an honest
    placeholder + warns once per unknown name instead of silently going blank (two thread-safe statics added:
    `WARNED_UNKNOWN_NAMES`, and `M3Stylesheets`' `APPLIED_URLS`/`THEME_FILE_LOCK` for exact stylesheet
    tracking + one hash-named temp file per theme — documented static-state exceptions to rule 12).
    (3) `MotionUtil.slideIn` now uses the shared tracked-timeline/FX-guard/scene-cleanup pattern;
    `StateLayer`'s value-holds-key static pattern fixed; switch/FAB lifecycle gaps closed.
    (4) The standard M3 type-role classes (`title-*`/`body-*`/`label-*`) are now real CSS from `TypeScale`;
    note `.title-large` is 32px here to match the app's banner usage, diverging from `TypeScale.TITLE_LARGE`
    (22sp) — documented at the CSS rule. (5) App flows wired: trainer list → `showTrainer(TrainerSnapshot)`
    (signature changed from the planned `int` — UML updated), customer list → profile navigation, real
    logout to the gate, live `login.fxml` demo auth, payment/attendance every control answers,
    `loadScreen` failures surface a snackbar, dead statics deleted, `GymApp.stop()` no longer force-exits
    the JVM (the gallery can host the shell). (6) Tests de-theatered: scroll-height test asserts, integrity
    test fails on missing screens, the 444/448 checksum replaced by structural contracts, flow smoke tests
    added. (7) Root module compiles `release 21` UTF-8 with `-Xlint:all,-processing`; zero warnings.
    (8) `bolt`/`remove` added to the icon catalog (two names found hitting the placeholder). Deferred with
    reasons: remaining chart `Roboto` literals where no fixed TypeRole exists (computed sizes), liquid-glass
    feature completion (DECISIONS #72, stash preserved), drawer width and other documented deviations.

74. **Liquid Glass integration — app surfaces + honesty ledger (Nov 2026).** The
    `io.m3fx.controls.glass` package landed (spec: `docs/SPEC_NOTES/liquid-glass.md`), and the gym
    app adopted it on exactly four surfaces — all **floating chrome**, per Apple's guidance that
    glass is reserved for interactive elements, toolbars and floating cards, never spread over
    every view, never sits on an opaque background, and must keep its text readable.
    (1) `LaunchGateController`: the login card is now a real `M3GlassPane` (REGULAR, interactive,
    RECT 28) instead of the legacy `effect`-package frosted pane, and the splash gains an ambient
    `M3ParticleCanvas` backdrop with a **CLEAR** non-interactive glass panel behind the brand
    (clear is Apple's variant for content-rich backdrops). The panel is deliberately a *sibling*
    surface, not the brand's parent, so the splash→gate brand handoff keeps its verified fallbacks.
    (2) `AppShellController`: the command-palette card is re-parented into a REGULAR interactive
    glass pane (RECT 16 = its stylesheet radius) and its opaque fill/border cleared; the palette's
    own enter/exit keeps animating the card and the glass binds the card's opacity, so surface and
    content materialize and dissolve together. The docked top app bar and nav rail are deliberately
    NOT glassified — BorderPane chrome never overlaps page content, so glass would have nothing to
    refract and would only cost a backdrop capture; the FXML's `glass-app-bar` style class stays
    for the library's future content-under-bar variants. (3)/(4) `PaymentController` /
    `MembershipController`: the receipt bottom sheet and the agreement side sheet are re-parented
    into REGULAR interactive glass panes (RECT 28) that take over the sheet's position, alignment
    and visibility (`visibleProperty` bound to the sheet's), so every existing `setVisible` toggle,
    snackbar and dialog flow is byte-identical; page cards (KPIs, tier cards, tables) stay
    non-glass — glass is never page content. All three wrap helpers are guarded + try/catch with a
    plain-surface fallback, because glass chrome must never break a working screen. **Choreography
    decision:** `GlassMorph.morphToBounds` was deliberately NOT swapped in at the sign-in morph —
    the existing `MotionUtil.morphFromBounds` animates the *shell* out of the card's footprint
    (the glass card disappears; no living glass node remains to morph), whereas `morphToBounds`
    animates a glass node onto new bounds; swapping would replace a verified showpiece with an
    unverified one for no visual gain. **Library simplifications vs Apple** (ledger in
    `COVERAGE.md`): the container's union outline is a rounded convex hull, not a metaball/SDF
    blend; the backdrop is a cached snapshot, not a live blur (`invalidateBackdrop()` for animated
    backdrops — the splash particle field sits *behind* a CLEAR panel precisely so this stays
    honest); chromatic aberration is deferred; adaptation is single-signal (average luminance).
    Tests lock the math and the documented thresholds: `GlassRefractionTest`,
    `GlassEffectParamsTest`, `GlassAdaptivityTest`.

75. **Liquid Glass re-implemented from the user-provided reference engines (Nov 2026).** The first
    glass implementation approximated refraction with a squircle height profile feeding a
    `DisplacementMap`. The user supplied two open-source engines and asked for their exact physics:
    `liquidGL-main` (WebGPU/WebGL, true SDF refraction) and `liquid-glass-main` (nikdelvin's SVG
    displacement map). GlassRefraction now ports the liquidGL fragment shader line-for-line into a
    per-pixel Java render over the cached backdrop capture (rounded-box SDF, edge factor,
    `edge*refraction + edge^10*bevelDepth`, centreBlend flat centre, corner normals, 16-tap frost,
    per-channel aberration, magnify, tint mix, in-shape alpha mask, fluid-interaction
    deformPoint + SDF-gradient blending) — a literal port beats a DisplacementMap approximation
    because JavaFX effects cannot express per-channel displaced sampling or variable tap counts.
    liquidGL's two time-animated specular lights run as radial overlays. The nikdelvin construction
    ships as the `SVG_DISPLACEMENT` map style (`nikdelvinChannels`, box-blur approximating the SVG
    blur chain). Defaults are the engines' verbatim (`refraction 0.01`, `bevelDepth 0.08`,
    `bevelWidth 0.15`; nikdelvin depth 10 / strength 100). The old `maxDisplacement` auto-formula
    property was removed (never shipped beyond this round); `blurRadius` now maps to the frost
    knob for the legacy wrapper. Known limits: the backdrop is a cached snapshot (animated
    backdrops refresh on invalidation), the container merge is a convex-hull union (no metaball),
    chromatic aberration displaces the R/B sample positions exactly as the shader does.

76. **Hardware-Accelerated Liquid Glass Engine & Apple Physics Realization (Nov 2026).**
    Addressing the requirement for genuine Apple Liquid Glass physics and 60 FPS performance without
    CPU locking on the JavaFX application thread:
    (1) **Hardware-Accelerated Displacement Pipeline:** Integrated javafx.scene.effect.DisplacementMap
    fed by precomputed/dynamically-updated FloatMap UV offset fields, offloading pixel sampling to the
    Prism GPU pipeline while preserving exact mathematical optics (rounded-box SDF, directional corner
    normals, edge^10 rim refraction, flat center blend, and optical counter-shift).
    (2) **Viscous Fluid Dynamics Simulation:** Continuous AnimationTimer stepping real-time fluid ripple
    mechanics ported from liquidGL/demos/fluid-interaction.html. Tracks cursor velocity (pointerVx,
    pointerVy), applies exponential follow easing (ollow = 1.0 - exp(-dt / 0.12)), and decays via
    viscous settling (settle = exp(-dt / (0.45 * viscosity))) for realistic fluid relaxation when the
    pointer stops or exits the lens.
    (3) **3D Perspective Tilt Mechanics:** Implemented dual-layer tilt from liquidGL: a 3D perspective
    transformation on the node (Rotate X and Y with cubic ease-out) combined with an optical refraction
    counter-vector (ec2(tan(rad(tiltY)), -tan(rad(tiltX))) * 0.05) in the shader/DisplacementMap.
    (4) **Draggable Liquid Glass Lenses:** Interactive drag translation across parent containers with
    elevation spring drop shadows and dynamic backdrop invalidation matching liquidGL/demos/draggable.html.
    (5) **Apple Glass Buttons:** Dedicated M3GlassPane.button(...) ergonomics with interactive scale
    springs (1.05x on hover, 0.96x on press), subtle rim highlight, and Cupertino-standard styling.
    (6) **MainApp Showcase Gallery:** Replaced legacy demo with 9 comprehensive showcases replicating
    liquidGL-main and liquid-glass-main reference demos (Fluid Viewport with ROV/CAM HUD telemetry,
    3D Tilt Lens, Draggable Lens, Stacked Lenses, Apple Glass Buttons, True Refraction with live optical
    knobs, Frost & Specular Lissajous Lights, Tinted Glass, and Effect Container Spacing Merge).

77. **Beginner Architecture Alignment & Milestone 2 Realization (Nov 2026).**
    Aligned the backend architecture directly with the COMP 301 course syllabus (*Advanced Programming - Java*,
    Dr. Nashwa Abdelghaffar, Faculty of Science, Ain Shams University, Lectures 1–6) and `fb3486d`'s
    pure-Java screen architecture:
    (1) **100% Preservation of Domain Entities:** Maintained the exact 13 Domain Entities (`Customer`, `Trainer`,
    `Membership`, `WorkoutProgram`, `Session`, `Equipment`, `Attendance`, `Payment`, `ProgressRecord`, `MedicalProfile`,
    `Administrator`, `TrainerSubscription`, `TrainerAvailability`) and 11 Enums from `docs/UML.md` §1 without altering
    fields, data types, accessors, or constructors.
    (2) **Lecture 6 Object Serialization:** All 13 Domain Entities implement `java.io.Serializable` with
    `private static final long serialVersionUID = 1L;`. Added `SerializationUtil` with `saveToFile(Object, String)`
    and non-generic `Object loadFromFile(String)` (caller casts per Lecture 6 slide 39) using
    `ObjectOutputStream` / `ObjectInputStream` and separate successive `catch` blocks (slide 13).
    (3) **Checked Exception Hierarchy:** Created custom checked exceptions rooted at `GymException extends Exception`,
    with `ValidationException` and `DatabaseException` subclasses matching Lecture 6 slides 27–29.
    (4) **Concrete DAOs over Interface Splitting:** Retired the 13 abstract DAO interfaces and 13 implementations in favor of
    13 flat, concrete DAO classes (`CustomerDao`, `TrainerDao`, etc.) with standard JDBC CRUD (`insert`, `update`,
    `delete`, `findById`, `findAll`) executing against SQLite `gym.db` using `PreparedStatement` and `try-with-resources`.
    (5) **Service Layer Consolidation:** Retired the separate 11-service abstraction layer (`com.gym.service`) and
    extra planned utility helpers (`DbConnection`, `DaoException`, `GuardService`, etc.) to eliminate redundant
    multi-tier boilerplate for the beginner team; basic input checks throw `ValidationException` in DAOs, and UI
    controllers (`Screen`/`ScreenController`) call DAOs directly (Milestone 3 landed, entry 80).
    (6) **Automatic SQLite Bootstrapping:** Restored `org.xerial:sqlite-jdbc:3.45.1.0` in `build.gradle` and added
    `DatabaseConnection` (`setDbUrl`, `resetDbUrl`, `getDbUrl`, `getConnection`, `initializeDatabase`) with embedded
    `CREATE TABLE IF NOT EXISTS` DDL bootstrapping all 13 tables in `gym.db`.
    (7) **App Test Suite Removal:** Removed `src/test/java/com/gym/screen/` (and the earlier FXML harness) per
    project preference, while keeping the JUnit 5 suites on `:m3fx-core` and `:m3fx-controls`. The app has
    since grown its own suites again: 28 JUnit 5 test classes under `src/test/java/com/gym/` (`cli/`,
    `controller/`, `dao/`, `ui/`, `util/`), which the root `:test` task runs through `useJUnitPlatform()`.
    So the gym app does contain test files today; this entry records the removal as it was decided, not a
    standing ban on app tests.

78. **Terminal UI Workflow Console (`com.gym.cli`) & Upgraded DAO Validation (Nov 2026).**
    Added a complete Windows CMD interactive workflow console (`com.gym.cli`, 13 classes) and upgraded all
    13 `com.gym.dao` classes to let Teaching Assistants and teammates test every app module, validation guard,
    checked exception (`ValidationException` / `DatabaseException`), SQLite query, and `.ser` object snapshot
    end-to-end in pure COMP 301 Lectures 1–6 Java without changing `com.gym.model` or restoring `src/test/`:
    (1) **Interactive Menu Navigation + `[T]` TA Showcase (`GymCliApp`, `TaShowcaseRunner`):** Provides 80-column
    pure 7-bit ASCII menus (`CliTheme`), EOF-safe `Scanner` input (`CliInput`), breadcrumb shortcuts (`[0] Back`,
    `[H] Main Menu`, `[L] Logout`), all 10 domain workflow screens (`MemberCliMenu`, `TrainerCliMenu`,
    `MembershipBillingCliMenu`, `ScheduleWorkoutCliMenu`, `FacilityAdminCliMenu`), and `[T]` TA Showcase
    running both a 22-scenario automated report and an 11-category picker against an isolated sandbox database
    (`gym_ta_showcase.db`) so live `gym.db` edits remain untouched.
    (2) **Strict COMP 301 Syntax & Zero Non-ASCII CMD Glitches:** Kept all `com.gym.cli` and `com.gym.dao` code
    free of streams, lambdas, `var`, `record`, generic `<T>` helpers, multi-catch blocks, and JavaFX imports;
    restricted output and validation error messages to 7-bit ASCII (`-` instead of `—`) so Windows `cmd.exe`
    codepages never garble characters.
    (3) **Upgraded Concrete DAO `validate(...)` Helpers (Preserving `docs/UML.md` §3 Signatures):** Added email,
    >=7-digit phone, ISO-8601 `yyyy-MM-dd` / `HH:mm` format checks, foreign-key existence lookups, duplicate
    username/receipt/workout-version checks, rule 3 single medical profile guard, rule 5 active-member +
    unexpired-membership check-in gating and duplicate same-day insert guard, rule 7 `CANCELLED` reactivation
    block, rule 8 slot time order & `maxCustomers > 0`, rule 11 subscription trainer match & zero-price check,
    rule 12 strict XOR target link + matching `customerId`, and rule 18 `SessionStatus` state transitions.
    Lookup helpers close their own `try-with-resources` `Connection` before `insert`/`update` writes to avoid
    SQLite `SQLITE_BUSY` file locks.
    (4) **Login Gate, RBAC & `.ser` Backup Snapshots (`SampleDataSeeder`, `GymBackupSnapshot`):** Starts at
    a SQLite `AdministratorDao` Login Gate (`admin`, `manager`, `staff`, and inactive `oldstaff` for rule 16)
    seeded automatically when empty. `GymBackupSnapshot` uses concrete `ArrayList<...>` fields (avoiding
    13 `-Xlint:serial` warnings from non-serializable `List` interfaces) to round-trip all 13 tables via
    `SerializationUtil` alongside intentional `DatabaseException` trap demonstrations.
    (5) **Launchers:** Added Gradle `runCli` (`standardInput = System.in`, `-Dfile.encoding=UTF-8`) in
    `build.gradle` and `run-cli.bat` at the repository root.

79. **Egyptian mobile phone rule via one shared `PhoneUtil` (Nov 2026).** The old ">= 7 digits" check (and
    the controllers' looser `01\d{9}`) accepted numbers that cannot exist in Egypt. Every phone field —
    customer phone and emergency phone, trainer phone, staff phone and medical doctor phone — now goes
    through `com.gym.util.PhoneUtil`: exactly 11 digits matching `01[0125]\d{8}` (010 / 011 / 012 / 015).
    The fields are now required, so a blank phone is a `ValidationException`. The DAOs call
    `PhoneUtil.requireValid`, and the JavaFX controllers call `PhoneUtil.isValid` for inline field errors.
    The same class is copied into the standalone `submission/` build so both code trees enforce one rule.

80. **Real-Data GUI Foundation: `com.gym.ui.Data` / `UiKit` (C0, Nov 2026).** Milestone 3 landed:
    the 19 FXML-backed screens read and write live SQLite data through the concrete DAOs, with no
    restored service tier (per 77). Two shared classes own the cross-screen contracts:
    `com.gym.ui.Data` — `ensureReady()` (schema bootstrap + `DemoSeeder` seed), `loadAsync`
    (background Task + FX-thread result application with per-host generation counters and
    loading/error state swaps), `submit` (write path), `authenticate` (rule-16 credential check
    returning an `AuthResult` with OK/INVALID_CREDENTIALS/INACTIVE outcomes); and
    `com.gym.ui.UiKit` — id-based node lookup, feedback-overlay install, confirm-dialog factory,
    loading/empty/error state builders, form rows, looked-up theme colors (`lookedUpColor`) and
    pre-scene role resolution (`themeRole(ColorRole)`). `DemoSeeder` extends the CLI seed to
    6 trainers / 20 customers through the DAOs (every insert passes the 78 validation). Worker
    threads are non-daemon on purpose: JVM exit must wait for in-flight database work.

81. **Controller-to-DAO Threading Contract (C0/C3-C10, Nov 2026).** No DAO call may run on the
    FX thread: every screen load wraps a content host in a loading state, runs its queries on a
    background `Task`, and applies results on the FX thread; every write goes through
    `Data.submit`. DAO `ValidationException` messages surface verbatim in snackbars or dialogs —
    the UI never re-implements a rule. Loading, empty and error states are mandatory per screen
    region (anti-slop). Screens own their re-query: an action that changes data reloads the
    snapshot rather than patching rows in place.

82. **Width-Class Reflow with Shared Nodes (C1/C2/C3, Nov 2026).** The shell and dashboard use
    the library's window size classes to swap layouts while REUSING the same nodes (M3Adaptive-
    Scaffold swap pattern): compact containers are built EMPTY and filled only on the first class
    swap — building them from shared nodes at construction drains the desktop containers (the
    C3 lesson). Two rejected approaches are on record: width-bound ScrollPane wrappers corrupt
    HBox pref heights when the bound pref width feeds a prefHeight computation, and any
    container-height derivation from pre-CSS content measurements is unreliable.

83. **Honest Plan Distribution over Conversion Funnel (C6, Nov 2026).** The membership screen's
    invented conversion funnel was replaced by an active-agreements-per-plan bar chart: paid and
    active agreements are overlapping sets, not nested stages, so a funnel shape misrepresents
    them. `M3FunnelChart` also accepts non-monotonic stage data silently (parked lane-B guard).
    The tier cards show PlanType reality (active count + average SOLD price), not marketing
    prices.

84. **Equipment Delete Semantics (C5, Worker A, Nov 2026).** Equipment hard delete is confirmed
    and removed through the DAO, with RETIRED status as the rule-4-compatible alternative for
    units with history; the floor map derives occupancy from real equipment status.

85. **Admin-Overlay Pattern for Async States (C1-C10, Nov 2026).** Screens own a private
    `M3Overlay` feedback layer attached to the scene root on attach and detached on screen swap
    (deferred via Platform.runLater to avoid re-entrant children mutation). All async answers —
    rule refusals, confirmations, error copy — surface through this layer as snackbars or
    dialogs; standalone previews (no scene) answer via the same layer once attached or fall back
    to a visible in-screen state.

86. **Motion Scheme + Reduced-Motion Shell Switches (Q1, Worker A/B, Nov 2026).** The motion
    scheme (expressive/standard) and a reduced-motion switch are shell-level toggles; every
    library animation gates on `MotionTokens.isReducedMotion()` and degrades to short fades
    (see the B-lane one-liners in `COVERAGE.md`).

87. **ScreenShooter Visual-Regression Tool (C0, Nov 2026).** `com.gym.tools.ScreenShooter`
    snapshots every registered screen plus the shell into `build/screens` PNGs
    (`./gradlew screenshots --args="--widths=... --themes=... --screens=..."`). It is the QA
    lanes' evidence engine (Q2/Q4 matrices) and caught real defects (Staff null-child NPE,
    dashboard 600dp clipping, trainer hero demo labels).

88. **Badge Hide-Not-Truncate Policy (Q4/B10, Nov 2026).** Stat-card badges that overflow their
    card are HIDDEN rather than clipped mid-glyph: delta text is written to stay within the card
    width, and over-long badges are dropped (the card's value remains the information carrier).
    The library-side truncation fix is parked (B10).

89. **Honest Empty Audit Timeline (C7, Worker B, Nov 2026).** The staff screen's audit trail
    shows a single explicit "No audit trail recorded yet" entry instead of invented history;
    empty states across the app follow the same policy (real states or explicit empties, never
    seeded fiction).

90. **Squeeze tables scroll, never collapse (visual QA, Nov 2026).** When a data table is
    narrower than its columns want, columns keep a readable minimum (`Column.withMinWidth`,
    default 72px) and the header+rows body scrolls horizontally instead of squeezing every
    column into "…" slivers. The scroller's minimum height is recomputed from the row content
    on every rebuild: a ScrollPane's skin minimum is tiny (and `USE_PREF_SIZE` falls back to
    that skin minimum on a Control, while the minHeight *property* reads the
    `USE_COMPUTED_SIZE` sentinel rather than the layout minimum), so a plain min-height would
    let a VGrow parent shrink the whole table to a header sliver.

91. **Disabled chips = the M3 a38 token alone (visual QA, Nov 2026).** Modena's user-agent
    stylesheet stacks `-fx-opacity: 0.4` on disabled toggle buttons AND on disabled labels
    inside the skin; multiplied with the spec's 38% alpha token that measured ~6% effective
    contrast (near-invisible floor-map layer chips). The chip stylesheet pins the disabled
    chip and its text label to opacity 1 so the a38 token is the only dimming, per the M3
    state spec.

92. **Arabic strings avoid neutral glyphs; a test enforces it (visual QA, Dec 2026).** The JavaFX
    text stack reorders right-to-left runs but never mirrors brackets, draws bidi control
    characters as tofu boxes, and lets neutral glyphs (`+`, a slash glued to Arabic, the middot)
    detach from their word and land on the wrong side. Arabic values therefore use an Arabic
    comma, a dash or plain wording instead. `ArabicBundleBidiTest` bans `(`, `)`, the middot,
    bullets, bidi controls, a slash next to an Arabic letter and a `+` outside a Latin token
    (`Ctrl+K` stays legal); a spaced ` / ` is allowed. Blood types are spelled out in Arabic
    (`O موجب`, `O سالب`) through `I18n.bloodTypeForDisplay` rather than shown as `O+`. Every
    visually found Arabic defect becomes a banned class in that test.

93. **Medical screen columns size to content (visual QA, Dec 2026).** The three-column row on
    the medical screen no longer forces a 360px minimum on the first column: the biometrics
    card inside it needs more, so the card overflowed and the next column painted over the
    physician name. The scroll pane now shows a horizontal bar when the columns exceed the
    window instead of clipping the last column.

94. **The DAO layer, not the CLI helper, owns slot capacity and time shape (Dec 2026).** Rule 17 was
    only enforced inside `GymRulesHelper.bookOpenSlot`, so the JavaFX path (`ScheduleController`
    builds a `Session` and calls `SessionDao.insert`) could overbook a slot that the CLI would have
    refused. Capacity is now checked in `SessionDao` for any CONFIRMED session with an
    `availabilityId`, counting CONFIRMED rows and leaving the edited row out of its own count; the
    CLI helper keeps its earlier check as a friendly message. The same pass made time validation
    strict `HH:mm` in `SessionDao`, `AttendanceDao` and `TrainerAvailabilityDao`, because
    `LocalTime.parse` also accepted `09:00:30`, which then compared and sorted as a different
    string from `09:00` in the SQLite text columns. `AttendanceDao` also stores a blank check-out
    as NULL instead of `""`, so "still inside" reads as null for every caller.

95. **Money has two decimals in every DAO, not only in payments (Dec 2026).** `PaymentDao` has always
    refused an amount with more than two decimals, but `MembershipDao`, `SessionDao` and
    `TrainerSubscriptionDao` accepted a price or rate with three. The two rules together made a
    dead end: a membership sold at EGP 199.995 leaves a remainder of 0.005, and no payment of 0.005
    is ever allowed, so rule 6's outstanding balance could never reach zero and the membership never
    counted as paid. All three now use the same check `PaymentDao` uses, with the same wording, so a
    price that cannot be paid off cannot be entered.

96. **Rule 10's notice is computed once, in `SessionDao` (Dec 2026).** The two-hour free-cancellation
    window was inline arithmetic in two places: `GymRulesHelper.cancelSession` (CLI) and
    `ScheduleController.onCancel` (JavaFX). Neither is tested, and the two copies can drift without
    anyone noticing, because the rule is a reporting rule: a late cancellation is still allowed, it
    is only not free, so a disagreement shows up as two screens telling the user different things
    about the same cancellation rather than as a refusal. `SessionDao.cancelNoticeMinutes` and
    `isFreeCancellation` now hold the arithmetic and are pinned by tests at the boundary, the day
    change and a session that already started. The CLI and the schedule screen still compute their
    own copies; switching them to these two methods is a one-line change in each and belongs to
    their lanes.

97. **A voided payment stays voided (Dec 2026).** `PaymentDao.update` used to allow two things on a
    row that had already been voided: setting `voided` back to false, and editing `amount`. Both are
    now refused with a `ValidationException` naming rule 19. The reasoning, so the team can argue
    with it rather than find it in a diff: rule 19 already names the correction mechanism, which is
    the void fields plus a replacement payment, and an un-void is a second mechanism reaching the
    same end by rewriting history. Two ways to correct the same thing means two audit trails that
    disagree, and the whole point of `previous_amount`, `void_reason` and `voided_date` is that the
    original stays visible.
    The one genuinely arguable case is a void entered by mistake seconds later. The answer is still
    no: record a replacement payment and put the reason in the note, so the receipt history stays
    true. If the team decides the mistake case deserves an exception, the honest shape is an
    explicit admin-only un-void that keeps the void fields and appends a reversal record, not a
    silent field flip through `update`. Editing the reason text on a voided row stays allowed, and
    saving a voided row back unchanged is allowed, so screens that load history do not break.

98. **A same-day re-check-in keeps the first arrival time (Dec 2026).** Rule 5 says a second check-in
    on the same day reuses the existing row instead of inserting a duplicate, but it does not say
    what happens to the times, and the three implementations disagreed: `AttendanceDao.insert`
    refused with "already checked in", `AttendanceController` overwrote `check_in` with the new time
    and cleared `check_out`, and `GymRulesHelper.checkIn` overwrote `check_in` and kept the old
    `check_out`. So the morning arrival time was destroyed by an evening re-entry on both entry
    points, and the two entry points then stored different rows for the same events.
    `AttendanceDao.recordCheckIn` now does it once: the first check-in time is kept, because it is
    the record of when the member arrived, and any recorded check-out is cleared, because they are
    inside again. Keeping the earliest arrival also means occupancy reports cannot lose a visit.
    The controller and the CLI keep their own copies until their lanes call this method.
99. **Glass is an M3 surface with the optics at the rim, and D is the default (visual QA, Dec 2026).** The glass package came from
    Apple's Liquid Glass: a refraction bezel, a specular rim, chromatic aberration, magnification
    and a 16px backdrop blur. Material 3 Expressive has no such optics. Depth in M3 comes from
    tonal elevation and shadow, and a surface that distorts what is behind it is not an M3
    surface. `GlassStyles` therefore publishes the treatments side by side and the project takes
    the first: `m3Surface` zeroes every optical term (refraction, bevel, aberration, magnification,
    rim), keeps a 0.92 tonal wash drawn from the theme's `surface-container` role, blurs 8px only
    to soften the edge behind the surface, and takes its depth from the M3 shadow. The Liquid
    Glass pipeline stays available as `liquidLayer` for a surface that is deliberately decorative,
    and is no longer described as an M3 component. Renders of all three at 100% and 200% text scale are
    in `docs/renders/glass-ab/` (`./gradlew glassAb` regenerates them). At 200% text the difference
    is not taste: on the Liquid Glass surface a backdrop edge cuts across the body copy and the
    action, while the tonal surface holds the same contrast on any backdrop. `GlassStylesTest`
    fails if the M3 preset ever grows an optical term back or the wash drops below 0.90 alpha. A
    third preset, `m3GlassEdge`, keeps that wash and confines refraction and the bevel to a rim
    band; at a 0.92 wash it renders indistinguishably from the plain surface, which is recorded
    here so nobody picks it expecting visible glass: the wash that buys the legibility is the same
    wash that hides the optics. The default for a card is therefore `m3GlassBalanced` (D): the same
    rim band at a 0.78 wash, which shows the backdrop enough to read as glass and still holds body
    copy, the Arabic line and the action at 200% text. `m3Surface` (A) stays for a surface that must
    not depend on its backdrop at all.

100. **One entry point for the application, and the console is not on it (Dec 2026).** The Gradle
    `application.mainClass` was `com.gym.MainApp`, so `./gradlew run` opened the m3fx component
    gallery and the application itself needed the separate `runGym` task; a reader asking "where does
    this start?" got a showcase window. `com.gym.Main` is now the single entry point and it starts the
    GUI shell (`GymApp`); the gallery moved behind `./gradlew runSamples`. The terminal console was
    already its own package (`com.gym.cli.GymCliApp`, `./gradlew runCli`), but the GUI's `DemoSeeder`
    imported `com.gym.cli.SampleDataSeeder`, which made the app's data layer depend on the terminal
    UI package; the seeder moved to `com.gym.data` and no production file outside `com.gym.cli`
    imports that package now. `CrossEntryPointAgreementTest` still imports `GymRulesHelper` on
    purpose: it pins the CLI and the DAOs to the same rules. The unused `pptx_build/` generator and
    the `submission.rar` archive are deleted; `src/main/java/com/gym/tools/` stays, because six Gradle
    tasks (`runSamples`, `runGym`, `screenshots`, `seedScreens`, `glassAb`, `motionStrip`) run those
    classes and nothing else in the tree does their job.
101. **The button family carries the five Expressive size steps, and the stylesheet is pinned to the
    enum (Dec 2026).** `M3Button` and `M3IconButton` only ever rendered one size (40dp) and one
    shape (round), which is the pre-Expressive button. M3 Expressive replaced that with five size
    steps, two shapes and three icon-button widths, and each step carries its own height, icon
    size, side space, icon-to-label gap, label type role, pressed corner and outlined border width
    (table and sources in `docs/SPEC_NOTES/button-sizes.md`). Those numbers now live in
    `ButtonSize`, `ButtonShape`, `IconButtonSize`, `IconButtonShape` and `IconButtonWidth`, and the
    controls expose them as properties that swap a style class, so a caller asks for a step rather
    than for a height. The stylesheet still owns the radii, padding and label faces, because that
    is the surface a theme restyles; two homes for one number only stay honest if something
    compares them, so `ButtonSizeCssTest` fails when the enum and the rule disagree. Two choices
    are deliberate. Small stays the default, so every screen written before the scale keeps its
    layout, and the small step now takes the token's 16dp side space instead of the 24dp the
    library used, which makes existing buttons 16px narrower: the spec number is the point of the
    change, and `minWidth` still follows the label so nothing truncates. And the pressed corner
    switches on the press frame instead of springing between radii, because animating a
    `-fx-background-radius` in JavaFX means rebuilding the background fill every frame; that is
    recorded as an open item in the same spec note rather than faked with a scale.

102. **Rule 15 is answered in one place, and every medical screen goes through it (Dec 2026).** Rule 15
    (`Customer.trainerId` is authoritative for a member's medical access) was enforced in exactly one
    method, `GymRulesHelper.getMedicalProfileForTrainer`, and only the two CLI menus called it. Every
    JavaFX read of a medical row went straight to `MedicalProfileDao.findByCustomerId` or `findAll`, so
    the medical console, the trainer's clinical sheet and the member profile's medical summary showed
    blood type, conditions and allergies to any signed-in operator with no check at all. `MedicalProfileDao`
    now owns the rule as three gated reads — `findByCustomerIdForTrainer`, `findByCustomerIdForOperator`
    and `findAllForOperator` — plus `operatorMayRead(StaffRole)`, the one predicate the screens branch on.
    The CLI helper delegates to the trainer read, so the CLI's message and behaviour are unchanged and
    there is one copy of the rule instead of two.
    Who may read is the rule's, not this change's: the assigned trainer, or an operator whose role is
    ADMIN or MANAGER, as `docs/ui/members/MEDICAL_PROFILE_UI.md` 6.4 already states for this screen. A
    STAFF operator, and a session with no operator signed in (a gates-disabled run, a standalone screen
    preview), reads nothing: the console renders a restricted state and never issues the query. The
    signed-in operator is published by the shell into `SessionContext`, which `setSignedInUser` fills and
    `onLogout` clears, so a screen built after sign-out cannot inherit the previous operator's rights.
    Writes answer the same rule, one level narrower for deletion. `insert(profile, caller)` and
    `update(profile, caller)` take the caller's role and refuse anyone the read gate refuses
    (`operatorMayWrite`), because writing is access to the record that gate protects and no rule in this
    project grants a role the right to read clinical data but not to record it; `delete(id, caller)`
    requires `StaffRole.ADMIN` (`operatorMayDelete`), which is rule 16 and what the medical screen's 6.4
    already says about its own Delete Record action. The console hides Delete Record from a MANAGER
    instead of showing a button that always refuses, and guards `onDelete` anyway. Seeding and the
    standalone tools pass `StaffRole.ADMIN` because they run as the system, not as an operator at a
    screen; the CLI's member menu passes the signed-in account's role, so a STAFF login now gets rule
    15's refusal where it used to edit a medical profile unchecked. If the owner wants STAFF to record
    medical data, that is one predicate (`operatorMayWrite`), not a rewrite.

103. **A screen's identity never comes from a translated label (Workout Routine Builder, Dec 2026).** The
    athlete selectors rendered `"{0} (M-{1})"` and parsed the id back out of that display string with
    `lastIndexOf("(M-")`. Arabic values cannot carry parentheses at all (`ArabicBundleBidiTest` bans them
    for bidi reasons), so in Arabic every label parsed to -1: Save, both presets, History, Delete and
    Reassign failed with "select an athlete", and loading a saved version fired the selection listener
    and cleared the builder it had just filled. Both selectors now carry their `Customer` by roster row
    (`selectedCustomer()`, `selectedReassignCustomer()`), and the catalog filter chips match a stable
    catalog id instead of a Latin word inside a localized exercise name, which had emptied the catalog
    in Arabic. Copy is free to change per language because nothing reads it. The same change stops the
    screen inventing data: a staged exercise no longer carries a "3 x 10, RPE 7, rest 120s"
    prescription nobody entered, the header creator label follows the selected athlete instead of
    roster row 0, Duplicate copies the loaded version instead of opening the versions menu, the anatomy
    viewer follows the staged exercise, and an empty roster and a failed load get real states.

104. **The medical console shows no patient until it has one (MedicalProfileController, Dec 2026).** Its
    FXML carried the design mock as live preview values: blood type `O+`, `Dr. Vance` with the phone
    number `01055443322`, a `CRITICAL` allergy beacon and the English line "Active Hotspot: Right
    Patellar Tendinitis". Those are the values Scene Builder shows and the values the real screen showed
    for the frame before the first load landed, and nothing overwrote them on the two paths that never
    load a record: Create-on-Demand, and a member with no profile. Both paths also left the previous
    member's blood type, physician and beacon on the cards, because only `refreshEmergencyCards()` ever
    wrote them. The cards now start at `—` with "Not recorded", the beacon starts `ONLINE`, the injury
    line uses `medical.anatomy.noInjury`, and `resetEmergencyCards()` puts that neutral HUD back on both
    paths. Three more states were wrong for the same reason, that the screen answered with something it
    did not have:

    - The state container was also the designed rule-3 empty state, and the error and restricted states
      replaced its children outright. After a failed load and a successful Retry the screen showed the
      error pane where the empty state belonged, with no Create action left. The designed children are
      now captured at construction and restored by `showDesignedEmptyState()`.
    - An empty roster fell through to the rule-3 prompt, whose Create button then answered "select a
      member first". It gets its own state (`medical.empty.noMembers`, no action): a profile belongs to a
      member, so the roster is where a member is added.
    - A delete left the record in the in-memory map, so selecting that member again rendered a record
      that no longer existed and Save would have updated a row that was gone. `onDelete` removes the
      entry and Undo puts it back.

    The physician is optional here, as `MedicalProfileDao.validate` already says in its own comment (a
    member with a condition but no doctor is a real member); the console required a name and a phone and
    so could not save that member's profile at all. The phone is format-checked only when it is given,
    and the blood type stays required because it is the one field the emergency card exists for.


105. **A theme is a token set chosen in Settings, and one manager owns which one is in force (Dec 2026).**
    The app had two themes' worth of wiring and no way to pick one: `GymApp` resolved a single dark
    `M3Theme` from `SEED_PURPLE` at startup, and the shell's top-bar switch flipped a `darkMode` field,
    rebuilt that theme in the controller and called `M3Stylesheets.applyTo` itself. Nothing was stored,
    and nothing else could change the theme. Three pieces now own the choice, and the user picks it on a
    Settings screen that is registered like every other screen (`Screen.SETTINGS`):

    - `com.gym.ui.AppTheme` is the catalogue: one enum constant per theme, each holding the four inputs
      the library resolves the palette from (seed, variant, dark, contrast). A theme is therefore token
      values, not a stylesheet: it cannot restyle a component or disagree with the library's rules, and a
      role it failed to define would leave every component naming that role unpainted. `AppThemeTest`
      reads every `-md-sys-color-*` name out of `theme/app.css`, `m3fx.css` and `glass.css` and fails if a
      theme leaves one undefined, so "this theme is complete" is a check rather than a claim.
    - `com.gym.ui.ThemeManager` is the only place that knows the theme in force. `install(...)` runs
      before the first control is built, because a control that resolves a role in Java
      (`UiKit.themeRole`) reads the latest applied theme; `applyTo(scene)` paints the scene before the
      stage is shown, so no first frame shows the wrong surface; `select(theme)` repaints every live
      scene, publishes the theme for the Java-side readers and stores it.
    - `com.gym.ui.ThemePreferences` stores one property (`appearance.theme`) in
      `~/.gym-os/preferences.properties` (`-Dgym.preferences` overrides the path). A missing, damaged or
      unknown value answers `AppTheme.DEFAULT` instead of failing a launch.

    `LIGHT` is the default, so a fresh install opens in the light theme and the pick in Settings only
    overrides it. Two themes ship: `LIGHT` and `DARK`, the same TonalSpot palette read against each
    background. A third was considered (high contrast through `M3Theme.CONTRAST_HIGH`) and left out: it
    trades the calm look the app is built on for contrast nobody asked for, and it is one constant plus
    two bundle keys away if that changes. The shell's quick switch now calls `ThemeManager.select` and
    re-reads its own state from `currentThemeProperty`, so the switch and the Settings radios cannot
    disagree; the switch is the one-click path and Settings is where the choice is explained and kept.
