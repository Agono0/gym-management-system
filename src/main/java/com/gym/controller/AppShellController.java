package com.gym.controller;

import com.gym.model.StaffRole;
import com.gym.ui.AppTheme;
import com.gym.ui.Data;
import com.gym.ui.I18n;
import com.gym.ui.ThemeManager;
import com.gym.util.DatabaseConnection;
import io.m3fx.controls.appbar.M3TopAppBar;
import io.m3fx.controls.appbar.TopAppBarVariant;
import io.m3fx.controls.button.ButtonVariant;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.button.M3SplitButton;
import io.m3fx.controls.chip.ChipVariant;
import io.m3fx.controls.chip.M3Chip;
import io.m3fx.controls.command.M3CommandPalette;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.effect.M3PulseBeacon;
import io.m3fx.controls.glass.GlassEffectParams;
import io.m3fx.controls.glass.GlassShape;
import io.m3fx.controls.glass.M3GlassPane;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.iconbutton.IconButtonVariant;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.internal.MotionUtil;
import io.m3fx.controls.internal.SpringAnimation;
import io.m3fx.controls.layout.WindowSizeClass;
import io.m3fx.controls.list.M3ListItem;
import io.m3fx.controls.menu.M3Menu;
import io.m3fx.controls.nav.M3NavDestination;
import io.m3fx.controls.nav.M3NavigationBar;
import io.m3fx.controls.nav.M3NavigationRail;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.selection.M3Switch;
import io.m3fx.core.token.MotionTokens;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Bounds;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Controller for the Adaptive Application Shell — the host of all 18 Gym-OS screens.
 * Conforms to docs/ui/shell/APP_SHELL_UI.md Section 7 contract.
 *
 * <p>The node tree lives in {@code src/main/resources/fxml/app-shell.fxml}, which names this
 * class as its {@code fx:controller}, so the shell opens in Scene Builder. The constructor
 * loads that file through {@link FxmlSupport}; {@link #wireView()} then attaches the handlers,
 * listeners and state-dependent values the markup cannot hold. Navigation goes through the
 * {@link Screen} registry: {@link #loadScreen(Screen)} instantiates a screen controller, which
 * loads its own FXML, and the shell mounts the returned root in the workspace.
 *
 * <p>No business logic: the shell owns navigation, chrome state (rail, responsive class, theme,
 * language, motion) and the identity the login gate publishes. Its one database contact is the
 * read-only probe behind the DB pill in the top bar.
 *
 * <p>Motion: page swaps stay synchronous (the new page is in the scene graph as soon as
 * {@link #loadScreen(Screen)} returns; the fluid enter animation is applied afterwards),
 * and the navigation rail carries an Apple-style highlight pill that springs between
 * destinations.
 */
public class AppShellController implements ScreenController {

    /**
     * Scene-root property key under which this shell publishes itself so screen controllers can
     * reach it with a guarded, static-free lookup (the same key
     * {@code GymAppFullInteractiveAuditTest} reads). Plain constant, never mutable state.
     */
    public static final String SHELL_CONTROLLER_KEY = "appShellController";

    /**
     * Corner radius of the command palette's glass surface, matching the
     * {@code .m3-command-palette-card} stylesheet radius (16px) so the floating card keeps its
     * established geometry when its opaque surface moves onto liquid glass.
     */
    private static final double COMMAND_PALETTE_GLASS_RADIUS = 16;

    // Motion state (plain fields).
    /** Apple tab-bar style highlight that springs to the selected rail destination. */
    private Region navHighlightPill;
    /** True once the pill has snapped to its first valid geometry (later moves spring). */
    private boolean pillPlaced;
    /** The button the pill currently sits on — dedupes retargets from layoutBounds listeners. */
    private ToggleButton lastPillTarget;
    /** Last pill target geometry (for the retarget dedupe guard). */
    private double lastX, lastY, lastW, lastH;
    /** Spring-driven pill size (a Region's width/height are read-only during layout). */
    private final SimpleDoubleProperty pillWidth = new SimpleDoubleProperty();
    private final SimpleDoubleProperty pillHeight = new SimpleDoubleProperty();

    /** Compact icon button displayed in the rail header when collapsed. */
    private M3IconButton collapsedActionBtn;
    /** Cached list of all navigation destination toggle buttons. */
    private final List<ToggleButton> navButtons = new ArrayList<>();
    /** Rail collapsed state. */
    private boolean railCollapsed = false;

    // ---- Responsive shell state (docs/SPEC_NOTES/app-ui-foundation.md §6.1) ----
    /** Bottom navigation bar shown only in the compact width class. */
    private M3NavigationBar navBar;
    /** Index within the compact bar's primary destinations of the current screen. */
    private int compactPrimaryIndex;
    /** Current window width class (library breakpoints; "large" is the >= 1200 refinement). */
    private WindowSizeClass widthClass = WindowSizeClass.EXPANDED;
    /** True inside EXPANDED once the window is >= 1200 (wider workspace padding). */
    private boolean largeWindow;
    /** True from 1500px: the long title and the DB pill only fit whole this wide. */
    private boolean xlWindow;
    /** User override of the rail state; null = follow the current width class default. */
    private Boolean railOverride;
    /** The compact bar's primary destinations (rail keys, bar order). */
    private static final String[] COMPACT_PRIMARY_KEYS = {
        "navDashboard", "navCustomers", "navTrainers", "navSchedule"};

    /**
     * The Apple-style launch gate (splash → login → morph), created lazily and reused for
     * sign-out. Only touched when this shell was launched with the launch gates enabled (see
     * {@link #AppShellController(boolean)}); tests never construct it.
     */
    private LaunchGateController launchGate;

    /**
     * Whether this shell was started by the real launcher, which asks for the splash → login →
     * morph choreography. Decided once by {@code GymApp.start(Stage)} from the launch arguments
     * and held here for the lifetime of the shell: sign-out and the command palette return to
     * the gate instead of the in-shell Authentication Vault screen when it is on.
     */
    private final boolean launchGates;

    /**
     * Controller instance created by the most recent successful {@link #loadScreen(Screen)} call,
     * so cross-screen handoffs ({@link #openScreenViaRail}) can pass data to the freshly loaded
     * screen.
     */
    private Object lastLoadedController;

    /**
     * Lazy overlay host for shell-level dialogs (the Documentation window). Attached to the scene
     * root on first use, mirroring the {@code installFeedbackLayer} pattern of the trainer
     * screens. Status feedback does not go through it: see {@link #statusBar}.
     */
    private M3Overlay shellFeedback;

    /**
     * The shell's status bar: the row under the content area that every screen's feedback lands
     * on. Created by {@link #installStatusBar()} in {@link #wireView()}.
     */
    private io.m3fx.controls.status.M3StatusBar statusBar;

    // ---- View fields, injected from app-shell.fxml by FxmlSupport.load ----
    @FXML private StackPane viewRoot;
    @FXML private BorderPane rootShellPane;
    @FXML private M3TopAppBar topAppBar;
    @FXML private M3IconButton railToggleBtn;
    @FXML private HBox topRow;
    @FXML private HBox searchTriggerBar;
    @FXML private HBox telemetryPill;
    @FXML private M3PulseBeacon dbSyncBeacon;
    /** The pill's status text; written only by {@link #renderDbStatus()}. */
    @FXML private Label dbStatusLabel;
    /** Opens the appearance menu: reduce motion, motion scheme and theme, each named. */
    @FXML private M3IconButton appearanceButton;
    /** I18n: English ↔ العربية toggle; re-renders the current screen on switch. */
    @FXML private M3Chip langChip;
    /** The last screen the shell loaded (locale switches re-load it). */
    private Screen currentScreen;
    @FXML private M3Chip userRoleChip;
    /** The Ctrl+K badge inside the search trigger; hidden when the cluster is tight. */
    @FXML private Label shortcutBadge;
    /** The signed-in identity from the login gate (null until a gate sign-in publishes it). */
    private String signedInName;
    private StaffRole signedInRole;
    @FXML private M3IconButton logoutBtn;

    @FXML private M3NavigationRail navigationRail;
    @FXML private M3SplitButton globalActionSplitBtn;
    @FXML private ToggleButton navDashboard;
    @FXML private ToggleButton navCustomers;
    @FXML private ToggleButton navTrainers;
    @FXML private ToggleButton navSchedule;
    @FXML private ToggleButton navMemberships;
    @FXML private ToggleButton navEquipment;
    @FXML private ToggleButton navAttendance;
    @FXML private ToggleButton navPayments;
    @FXML private ToggleButton navStaff;
    @FXML private ToggleButton navSettings;
    @FXML private ToggleButton navHelp;

    @FXML private StackPane contentArea;
    @FXML private M3CommandPalette commandPalette;
    @FXML private StackPane globalSnackbar;

    /**
     * Loads {@code /fxml/app-shell.fxml} into this instance and initializes all behavior. The
     * file names this class as its {@code fx:controller} and the loader is handed this object,
     * so the constructor stays the single entry point. Every {@code @FXML} field is assigned
     * before {@link #wireView()} and {@link #initialize()} run.
     *
     * <p>This is the constructor for a caller that did not ask for the launch gates: the test
     * suite and the m3fx gallery build the shell this way and get the plain dashboard.
     */
    public AppShellController() {
        this(false);
    }

    /**
     * Builds the complete shell view and initializes all behavior, with the launch mode decided
     * by the launcher. Same ordering semantics the FXMLLoader provides: the node tree exists and
     * every field is assigned before the {@code initialize()} work runs.
     *
     * @param launchGates true when the real launcher started this shell, so sign-out and the
     *                    palette's account action re-open the login gate instead of loading the
     *                    in-shell Authentication Vault screen
     */
    public AppShellController(boolean launchGates) {
        this.launchGates = launchGates;
        viewRoot = FxmlSupport.load(this, "app-shell");
        wireView();
        initialize();
    }

    /**
     * Wires behavior onto the nodes loaded from {@code app-shell.fxml}: handlers, listeners,
     * tooltips and the state-dependent values (motion switches, language chip) that the markup
     * cannot hold.
     */
    private void wireView() {
        installStatusBar();
        topAppBar.setPrefHeight(64.0);
        // Q4: the title label must not pin the top-bar minimum - it ellipsizes instead.
        Label shellTitle = (Label) topAppBar.lookup(".m3-top-app-bar-title");
        if (shellTitle != null) {
            shellTitle.setMinWidth(0);
        }
        railToggleBtn.setOnAction(e -> onToggleRail());
        searchTriggerBar.setOnMouseClicked(e -> onOpenCommandPalette());
        // B/Q3: the search trigger is keyboard operable too (Tab to it, Enter/Space opens
        // the palette; Ctrl+K works anywhere in the scene via the shell accelerator).
        searchTriggerBar.addEventHandler(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ENTER
                    || e.getCode() == javafx.scene.input.KeyCode.SPACE) {
                onOpenCommandPalette();
                e.consume();
            }
        });
        // The pill starts in its checking state: nothing has probed the database yet, so it
        // must not show a green "online" it has not verified.
        renderDbStatus();
        appearanceButton.setOnAction(e -> openAppearanceMenu());
        io.m3fx.controls.common.M3Tooltip.install(appearanceButton,
                I18n.tr("shell.appearance.tooltip"));
        userRoleChip.setOnAction(e -> onOpenUserMenu());
        logoutBtn.setOnAction(e -> onLogout());
        langChip.setText(I18n.tr("shell.lang.target"));
        io.m3fx.controls.common.M3Tooltip.install(langChip, I18n.tr("shell.lang.tooltip"));
        langChip.setOnAction(e -> onToggleLanguage());
        globalActionSplitBtn.setOnAction(e -> onFastCheckIn());
        navDashboard.setOnAction(e -> onNavDashboard());
        navCustomers.setOnAction(e -> onNavCustomers());
        navTrainers.setOnAction(e -> onNavTrainers());
        navSchedule.setOnAction(e -> onNavSchedule());
        navMemberships.setOnAction(e -> onNavMemberships());
        navEquipment.setOnAction(e -> onNavEquipment());
        navAttendance.setOnAction(e -> onNavAttendance());
        navPayments.setOnAction(e -> onNavPayments());
        navStaff.setOnAction(e -> onNavStaff());
        navSettings.setOnAction(e -> onNavSettings());
        navHelp.setOnAction(e -> onNavHelp());
        commandPalette.setVisible(false);
        commandPalette.setManaged(false);
        // B/Q3: Ctrl+K opens the command palette from anywhere in the shell scene (the
        // search placeholder promises it).
        viewRoot.addEventHandler(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.K
                    && e.isControlDown() && !e.isConsumed()) {
                onOpenCommandPalette();
                e.consume();
            }
        });
    }

    @Override
    public Parent getRoot() {
        return viewRoot;
    }

    private void initialize() {
        // Publish this shell in the scene-root properties once attached, so screen
        // controllers can find it with a guarded lookup (SHELL_CONTROLLER_KEY).
        rootShellPane.sceneProperty().addListener((obs, oldScene, scene) -> {
            if (scene != null && scene.getRoot() != null) {
                scene.getRoot().getProperties().put(SHELL_CONTROLLER_KEY, this);
            }
        });
        setupNavigationRail();
        setupResponsiveChrome();
        javafx.application.Platform.runLater(() -> {
            ScrollPane railScroll = (ScrollPane) navigationRail.lookup(".rail-scroll-pane");
            if (railScroll != null) {
                enableSmoothScrolling(railScroll);
            }
            setupNavRailMotion();
        });
        loadScreen(Screen.DASHBOARD);
        initCommandPalette();
    }

    /**
     * Wires the adaptive chrome to the window width (breakpoints come from the library's
     * {@link WindowSizeClass#forWidth}): compact hides the rail and docks a bottom navigation
     * bar, medium defaults to the collapsed rail, expanded to the expanded rail, and
     * large (>= 1200) adds a wider workspace padding. Runs on every width change; the chrome
     * is only re-applied when the class or the large flag actually flips.
     */
    private void setupResponsiveChrome() {
        buildCompactNavBar();
        rootShellPane.widthProperty().addListener((obs, oldWidth, width) -> {
            double w = width.doubleValue();
            if (w <= 0) {
                return; // pre-layout event, no real width yet
            }
            WindowSizeClass next = WindowSizeClass.forWidth(w);
            boolean nextLarge = next == WindowSizeClass.EXPANDED && w >= 1200;
            boolean nextXl = next == WindowSizeClass.EXPANDED && w >= 1500;
            if (next == widthClass && nextLarge == largeWindow && nextXl == xlWindow) {
                return;
            }
            xlWindow = nextXl;
            boolean classChanged = next != widthClass;
            widthClass = next;
            largeWindow = nextLarge;
            if (classChanged) {
                railOverride = null; // each class starts from its default
            }
            applyResponsiveChrome();
        });
    }

    /**
     * Applies the current width class to the shell chrome: rail visibility, bottom bar,
     * workspace padding, and the top row (whose 300px title clearance plus search and telemetry
     * cluster would otherwise pin the shell's minimum width above the compact breakpoints).
     * The command palette (Ctrl + K) stays the search answer where the search trigger is hidden.
     */
    private void applyResponsiveChrome() {
        boolean compact = widthClass == WindowSizeClass.COMPACT;
        boolean medium = widthClass == WindowSizeClass.MEDIUM;
        navigationRail.setVisible(!compact);
        navigationRail.setManaged(!compact);
        if (compact) {
            rootShellPane.setBottom(navBar);
        } else {
            rootShellPane.setBottom(null);
            boolean collapsed = railOverride != null ? railOverride : medium;
            applyRailCollapsed(collapsed);
        }
        // The search trigger needs the expanded title clearance (300px) to not overlap the app
        // bar title; below expanded the command palette (Ctrl + K) stays the search answer.
        boolean expanded = !compact && !medium;
        searchTriggerBar.setVisible(expanded);
        searchTriggerBar.setManaged(expanded);
        // The DB pill truncated to "DB: ..." between 1024 and the large class; it only shows
        // where it fits whole (below that the sync state is still visible on the dashboard).
        boolean pillFits = expanded && xlWindow;
        if (pillFits != dbWatchActive) {
            dbWatchActive = pillFits;
            if (pillFits) {
                startDbStatusWatch();
            } else {
                stopDbStatusWatch();
            }
        }
        telemetryPill.setVisible(pillFits);
        telemetryPill.setManaged(pillFits);
        // Q4: the motion switches widened the system cluster — the Ctrl+K badge only fits
        // at large widths; below it the placeholder alone carries the affordance.
        boolean large = widthClass == WindowSizeClass.EXPANDED && largeWindow;
        shortcutBadge.setVisible(large);
        shortcutBadge.setManaged(large);
        // Q4: the title clearance now differs per class — 380px fits the long title at
        // expanded; below it the compact title ('GYM-OS', ~174px with the menu button)
        // needs 200px so the system cluster (two switches wider since Q1) never overlaps
        // it at 600-840 widths.
        // Fonts differ per machine (Roboto is not bundled, the fallback is wider), so the long
        // title gets 440px and only appears from 1500px; the short title keeps 200px.
        boolean longTitle = expanded && xlWindow;
        topRow.setPadding(new Insets(0, 16, 0, longTitle ? 440 : 200));
        // The full product title runs under the system cluster at narrow widths; short forms
        // keep the app bar readable instead of overlapping it.
        // Q4: the medium top bar is too tight for the long title once the motion
        // switches share the system cluster — the short form reads better there too.
        topAppBar.setTitle(!longTitle ? I18n.tr("shell.title.short") : I18n.tr("shell.title.long"));
        contentArea.setPadding(largeWindow && !compact ? new Insets(0, 12, 0, 12) : Insets.EMPTY);
    }

    /**
     * The app-bar title for the current width class, re-read from the bundle. A language switch
     * has to call this: the title is set once by {@link #applyResponsiveChrome()} and otherwise
     * kept the language the shell was built in.
     */
    private void renderTopBarTitle() {
        boolean longTitle = widthClass == WindowSizeClass.EXPANDED && xlWindow;
        topAppBar.setTitle(longTitle ? I18n.tr("shell.title.long") : I18n.tr("shell.title.short"));
    }

    /**
     * The user chip's copy from the signed-in identity, or the signed-out state. One place,
     * because the chip is re-rendered on a language switch as well as on sign-in and sign-out.
     */
    private void renderSignedInUser() {
        if (signedInRole == null) {
            userRoleChip.setText(I18n.tr("shell.user.signedOut"));
            return;
        }
        userRoleChip.setText(I18n.tr("shell.user.chip",
                signedInName == null ? I18n.tr("shell.user.fallback") : signedInName,
                signedInRole));
    }

    /**
     * Builds the compact bottom navigation bar. The M3 spec allows 3-5 destinations per bar
     * (each cell is a fixed 64dp wide, so all 10 cannot fit a 600dp window), so the bar carries
     * the 4 primary destinations plus "More", whose menu holds the remaining 5 — every rail
     * destination stays reachable at compact width.
     */
    /**
     * The compact bar's destinations, read from the bundle. A destination carries its own label,
     * so this is also what a language switch rebuilds the bar from.
     */
    private List<M3NavDestination> compactDestinations() {
        List<M3NavDestination> destinations = new ArrayList<>();
        destinations.add(M3NavDestination.of(I18n.tr("shell.rail.dashboard"), "home"));
        destinations.add(M3NavDestination.of(I18n.tr("shell.rail.members"), "group"));
        destinations.add(M3NavDestination.of(I18n.tr("shell.rail.trainers"), "person"));
        destinations.add(M3NavDestination.of(I18n.tr("shell.rail.schedule"), "calendar"));
        destinations.add(M3NavDestination.of(I18n.tr("shell.rail.more"), "more"));
        return destinations;
    }

    private void buildCompactNavBar() {
        navBar = new M3NavigationBar(compactDestinations());
        navBar.setId("navBar");
        navBar.selectedIndexProperty().addListener((obs, oldIndex, index) ->
                onCompactNavSelected(index.intValue()));
    }

    /** Compact bar selection: the four primaries navigate, "More" opens the overflow menu. */
    private void onCompactNavSelected(int index) {
        if (index >= 0 && index < COMPACT_PRIMARY_KEYS.length) {
            compactPrimaryIndex = index;
            fireRailButton(COMPACT_PRIMARY_KEYS[index]);
            return;
        }
        openCompactMoreMenu();
    }

    /**
     * The compact overflow menu ("More"): the five destinations that do not fit the bar.
     * Choosing one fires the pinned rail destination (the same pathway as a rail click, so the
     * hidden rail's state stays consistent); on menu close the bar reverts to the last primary
     * destination because "More" itself is not a screen.
     */
    private void openCompactMoreMenu() {
        M3Menu menu = new M3Menu();
        menu.item(I18n.tr("shell.rail.plans"), M3Icon.symbol("favorite"), () -> navigateFromCompact("navMemberships"));
        menu.item(I18n.tr("shell.rail.equipment"), M3Icon.symbol("stats"), () -> navigateFromCompact("navEquipment"));
        menu.item(I18n.tr("shell.rail.attendance"), M3Icon.symbol("check"), () -> navigateFromCompact("navAttendance"));
        menu.item(I18n.tr("shell.rail.finance"), M3Icon.symbol("money"), () -> navigateFromCompact("navPayments"));
        menu.item(I18n.tr("shell.rail.staff"), M3Icon.symbol("lock"), () -> navigateFromCompact("navStaff"));
        menu.item(I18n.tr("shell.rail.settings"), M3Icon.symbol("settings"), () -> navigateFromCompact("navSettings"));
        menu.divider();
        menu.item(I18n.tr("shell.rail.help"), M3Icon.symbol("info"), this::onNavHelp);
        menu.popup().setOnHidden(e -> navBar.setSelectedIndex(compactPrimaryIndex));
        ToggleButton moreButton = compactNavBarButton(COMPACT_PRIMARY_KEYS.length);
        if (moreButton != null) {
            menu.showBelow(moreButton);
        }
    }

    /** Fires a hidden-rail destination on behalf of the compact chrome (loads the screen). */
    private void navigateFromCompact(String railButtonKey) {
        fireRailButton(railButtonKey);
    }

    /**
     * The bar's destination button at the given index (the library keeps the buttons as its
     * direct HBox children, in destination order).
     */
    private ToggleButton compactNavBarButton(int index) {
        List<ToggleButton> buttons = new ArrayList<>();
        for (Node child : navBar.getChildren()) {
            if (child instanceof ToggleButton button) {
                buttons.add(button);
            }
        }
        return index >= 0 && index < buttons.size() ? buttons.get(index) : null;
    }

    private void setupNavigationRail() {
        navButtons.clear();
        navButtons.add(navDashboard);
        navButtons.add(navCustomers);
        navButtons.add(navTrainers);
        navButtons.add(navSchedule);
        navButtons.add(navMemberships);
        navButtons.add(navEquipment);
        navButtons.add(navAttendance);
        navButtons.add(navPayments);
        navButtons.add(navStaff);
        navButtons.add(navSettings);
        navButtons.add(navHelp);

        for (ToggleButton btn : navButtons) {
            btn.setMinHeight(48.0);
            btn.setPrefHeight(48.0);
            btn.setGraphicTextGap(12.0);
            Tooltip.install(btn, new Tooltip(btn.getText()));
        }

        if (globalActionSplitBtn.getParent() instanceof javafx.scene.layout.Pane actionContainer) {
            collapsedActionBtn = new M3IconButton(M3Icon.symbol("bolt"), IconButtonVariant.FILLED);
            collapsedActionBtn.setAccessibleText(I18n.tr("shell.action.fastcheckin.title"));
            Tooltip.install(collapsedActionBtn, new Tooltip(I18n.tr("shell.action.fastcheckin.title")));
            collapsedActionBtn.setOnAction(e -> onFastCheckIn());
            collapsedActionBtn.setVisible(false);
            collapsedActionBtn.setManaged(false);
            actionContainer.getChildren().add(collapsedActionBtn);
        }
    }

    /**
     * Starts the Apple-style launch choreography (splash → login gate → fluid morph into this
     * shell). Called by {@code GymApp.start} only when the launch arguments asked for it, so
     * the tests, which call {@code start} directly, never enter here.
     */
    public void beginLaunchGates() {
        if (!launchGates) {
            throw new IllegalStateException(
                    "Launch gates were not requested for this shell; construct it with "
                            + "AppShellController(true) from the launcher instead.");
        }
        launchGate().beginLaunchGates();
    }

    /**
     * The node the launch gate morphs out of the login card: this shell's whole layout surface
     * (top bar + rail + workspace), so the card visibly expands into the entire app.
     */
    public javafx.scene.layout.Region getMorphTarget() {
        return rootShellPane;
    }

    /**
     * Ensures the currently displayed page is fully settled (identity transforms). Used by the
     * launch gate after the morph; a page that is mid-animation is re-entered with the standard
     * full-scale Apple entrance so it never ends up half-faded behind the gate.
     */
    public void settleCurrentPage() {
        if (contentArea.getChildren().isEmpty()) {
            return;
        }
        Node page = contentArea.getChildren().get(0);
        if (page.getOpacity() < 1.0 || page.getTranslateX() != 0 || page.getTranslateY() != 0
                || page.getScaleX() != 1.0 || page.getScaleY() != 1.0) {
            MotionUtil.enter(page, MotionUtil.MotionDirection.UP, 1.0);
        }
    }

    /** Lazily creates (once) and returns the shared launch gate. */
    private LaunchGateController launchGate() {
        if (launchGate == null) {
            launchGate = new LaunchGateController(this);
        }
        return launchGate;
    }

    /**
     * Navigates the shell to the given screen: instantiates its controller (which builds its
     * own view), clears any rigid pref-height constraint, mounts the view in the workspace
     * (inside a smooth-scrolling {@link ScrollPane} when the view has none of its own), and
     * plays the fluid entrance. Synchronous: the page is in the scene graph when this returns.
     */
    public void loadScreen(Screen screen) {
        currentScreen = screen;
        try {
            ScreenController controller = screen.create();
            lastLoadedController = controller;
            Parent view = controller.getRoot();

            // Clear any rigid prefHeight from root so it can expand dynamically. The min-height
            // stretch applies ONLY to roots that are not already a ScrollPane: pinning a
            // ScrollPane's min height to its own pref pins it to the FULL content height,
            // which defeats its scrolling and forces enormous layout passes (the reported
            // trainer-tab freeze).
            if (view instanceof Region region) {
                region.setPrefHeight(Region.USE_COMPUTED_SIZE);
                if (!containsScrollPane(view)) {
                    region.setMinHeight(Region.USE_PREF_SIZE);
                }
            }

            Node page;
            if (containsScrollPane(view)) {
                // View already has its own dedicated ScrollPane layout
                applySmoothScrolling(view);
                contentArea.getChildren().setAll(view);
                page = view;
            } else {
                // View needs smooth vertical scrolling
                ScrollPane sp = new ScrollPane(view);
                sp.setFitToWidth(true);
                sp.setFitToHeight(false);
                sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
                sp.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
                sp.setStyle("-fx-background-color: transparent; -fx-padding: 0;");
                enableSmoothScrolling(sp);
                contentArea.getChildren().setAll(sp);
                page = sp;
            }

            // Realize the page synchronously (CSS pass, which creates every control skin).
            // Without it, nodes that live under a Control whose skin is created lazily by the
            // CSS pass (ScrollPane, M3Card, M3DataTable, ...) are unreachable through
            // Node.lookup and getChildrenUnmodifiable traversal, so callers that inspect the
            // freshly loaded screen right away — screen controllers handing data over, tests
            // asserting the navigation result — see a half-detached subtree. This is
            // idempotent: the next pulse would run the same pass.
            page.applyCss();

            // Fluid entrance AFTER the synchronous swap: the page node is already in the
            // scene graph, so callers (and tests) that inspect state right after this
            // method returns always see the final navigation result. Exactly one page
            // child is ever present, so rapid navigation can never stack duplicates.
            MotionUtil.enter(page, MotionUtil.MotionDirection.UP, 1.0);
        } catch (Exception e) {
            System.err.println("Failed to load screen " + screen.key() + ": " + e.getMessage());
            e.printStackTrace();
            showShellStatus(I18n.tr("shell.status.loadFailed", screenDisplayName(screen.key())));
        }
    }

    /**
     * Navigates the shell to a detail screen on behalf of another screen: fires the pinned rail
     * button with the given key (the exact pathway of a rail click, so the ToggleGroup
     * selection and the highlight pill stay consistent), then loads the detail screen
     * synchronously and hands its freshly created controller to {@code setup} for data passing.
     * Both steps are guarded — a missing rail button or a failed load simply skips that step,
     * and {@code setup} never runs with a controller of the wrong type (callers instanceof-check).
     *
     * @param railButtonKey key of the pinned rail destination to fire (e.g. {@code navTrainers})
     * @param screen        the detail screen to load after the rail click
     * @param setup         receives the detail screen's controller (may be any object; callers check)
     */
    public void openScreenViaRail(String railButtonKey, Screen screen, Consumer<Object> setup) {
        fireRailButton(railButtonKey);
        loadScreen(screen);
        if (setup != null && lastLoadedController != null) {
            setup.accept(lastLoadedController);
        }
    }

    /** Fires the pinned rail destination with the given key (no-op when absent or disabled). */
    private void fireRailButton(String railButtonKey) {
        ToggleButton button = railButtonByKey(railButtonKey);
        if (button == null || button.isDisabled()) {
            return;
        }
        // Keep the compact bottom bar in sync when the fired destination is one of its primaries
        // (in-screen handoffs navigate through rail keys while the bar is showing).
        for (int i = 0; i < COMPACT_PRIMARY_KEYS.length; i++) {
            if (COMPACT_PRIMARY_KEYS[i].equals(railButtonKey)
                    && navBar.getSelectedIndex() != i) {
                compactPrimaryIndex = i;
                navBar.setSelectedIndex(i);
                break;
            }
        }
        boolean wasSelected = button.isSelected();
        button.fire();
        // JavaFX 21 ToggleButton.fire() toggles selection (setSelected(!isSelected())) before
        // firing the action, so firing an already-selected rail destination would deselect it
        // and leave the rail without a highlight. Restore it — the click pathway on a rail
        // button never deselects the destination it navigates to.
        if (wasSelected) {
            button.setSelected(true);
        }
    }

    /** Maps a rail destination key to its pinned field (direct, no tree search needed). */
    private ToggleButton railButtonByKey(String railButtonKey) {
        return switch (railButtonKey) {
            case "navDashboard" -> navDashboard;
            case "navCustomers" -> navCustomers;
            case "navTrainers" -> navTrainers;
            case "navSchedule" -> navSchedule;
            case "navMemberships" -> navMemberships;
            case "navEquipment" -> navEquipment;
            case "navAttendance" -> navAttendance;
            case "navPayments" -> navPayments;
            case "navStaff" -> navStaff;
            case "navSettings" -> navSettings;
            case "navHelp" -> navHelp;
            default -> null;
        };
    }

    /**
     * Puts the status bar in the shell's layout as the row under the content area.
     *
     * <p>Every screen's feedback lands here: the bar registers itself as its scene's presenter, so
     * each screen's overlay finds it instead of showing one of its own. That is why a message can
     * never sit on top of a screen any more - it owns a row of its own, and while nothing is
     * showing the row collapses to zero height, so the content keeps the space.
     */
    private void installStatusBar() {
        statusBar = new io.m3fx.controls.status.M3StatusBar();
        statusBar.setMaxWidth(Double.MAX_VALUE);
        rootShellPane.setBottom(statusBar);
    }

    /**
     * Surfaces shell-level feedback (a failed screen load, a language switch) on the shell's own
     * status bar.
     */
    private void showShellStatus(String message) {
        statusBar.show(message);
    }

    /** Human-facing screen name ("dashboard") for feedback messages. */
    private static String screenDisplayName(String screenKey) {
        return screenKey;
    }

    // ---- DB pill: the one status light the shell owns, and the only thing it proves ----

    /** What the pill knows right now; {@code CHECKING} until a probe has answered. */
    private enum DbState { CHECKING, ONLINE, OFFLINE }

    /** The last probe result. */
    private DbState dbState = DbState.CHECKING;
    /** Journal mode the probe read ("wal", "delete", ...); null when no probe succeeded. */
    private String dbJournalMode;
    /** True while a probe runs, so a slow check never stacks behind itself. */
    private boolean dbProbeInFlight;
    /** True while the pill is on screen and the probe loop is running. */
    private boolean dbWatchActive;
    /** Re-probes while the pill is visible; null until the pill first shows. */
    private Timeline dbStatusTicker;

    /**
     * Re-reads the database status and repaints the pill when the answer arrives. The probe runs
     * on {@link Data}'s background thread (no JDBC call may touch the FX thread), and a failure
     * is a state rather than an exception: the pill turns to its offline copy.
     */
    private void refreshDbStatus() {
        if (dbProbeInFlight) {
            return;
        }
        dbProbeInFlight = true;
        Data.submit(this::readJournalMode,
                journal -> {
                    dbProbeInFlight = false;
                    dbState = DbState.ONLINE;
                    dbJournalMode = journal;
                    renderDbStatus();
                },
                failure -> {
                    dbProbeInFlight = false;
                    dbState = DbState.OFFLINE;
                    dbJournalMode = null;
                    renderDbStatus();
                });
    }

    /**
     * The probe itself: opens the configured SQLite database and reads its journal mode. Runs on
     * {@link Data}'s background thread; any failure reaches the caller's error callback, so the
     * shell reports it instead of hiding it.
     */
    private String readJournalMode() throws Exception {
        try (Connection connection = DatabaseConnection.getConnection();
                Statement statement = connection.createStatement();
                ResultSet mode = statement.executeQuery("PRAGMA journal_mode")) {
            return mode.next() ? mode.getString(1) : null;
        }
    }

    /** Paints the pill and the beacon from {@link #dbState}; the only writer of both. */
    private void renderDbStatus() {
        switch (dbState) {
            case ONLINE -> {
                String mode = dbJournalMode == null || dbJournalMode.isBlank()
                        ? "SQLITE" : dbJournalMode.toUpperCase(Locale.ROOT);
                dbStatusLabel.setText(I18n.tr("shell.telemetry.db.online", mode));
                dbSyncBeacon.setStatus(M3PulseBeacon.BeaconStatus.ONLINE);
            }
            case OFFLINE -> {
                dbStatusLabel.setText(I18n.tr("shell.telemetry.db.offline"));
                dbSyncBeacon.setStatus(M3PulseBeacon.BeaconStatus.CRITICAL);
            }
            case CHECKING -> {
                dbStatusLabel.setText(I18n.tr("shell.telemetry.db.checking"));
                dbSyncBeacon.setStatus(M3PulseBeacon.BeaconStatus.SYNCING);
            }
        }
        telemetryPill.setAccessibleText(dbStatusLabel.getText());
    }

    /** Starts the probe loop: one check now, then one every 15 seconds while the pill is shown. */
    private void startDbStatusWatch() {
        if (dbStatusTicker == null) {
            dbStatusTicker = new Timeline(new KeyFrame(Duration.seconds(15), event -> refreshDbStatus()));
            dbStatusTicker.setCycleCount(Timeline.INDEFINITE);
        }
        refreshDbStatus();
        dbStatusTicker.playFromStart();
    }

    /** Stops the probe loop when the pill leaves the screen; the last result stays on the pill. */
    private void stopDbStatusWatch() {
        if (dbStatusTicker != null) {
            dbStatusTicker.stop();
        }
    }

    private void applySmoothScrolling(Node node) {
        if (node instanceof ScrollPane sp) {
            enableSmoothScrolling(sp);
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                applySmoothScrolling(child);
            }
        }
    }

    public static void enableSmoothScrolling(ScrollPane sp) {
        if (sp == null) return;
        sp.setPannable(true);
        sp.addEventFilter(javafx.scene.input.ScrollEvent.SCROLL, event -> {
            double deltaY = event.getDeltaY();
            if (deltaY == 0) return;

            Node content = sp.getContent();
            if (content == null) return;

            double contentHeight = content.getBoundsInLocal().getHeight();
            double viewportHeight = sp.getViewportBounds().getHeight();
            if (contentHeight <= viewportHeight) return;

            // Responsive 48px natural mouse-wheel step with direction handling
            double step = (deltaY > 0 ? -1.0 : 1.0) * (48.0 / (contentHeight - viewportHeight));
            double newVvalue = Math.max(0.0, Math.min(1.0, sp.getVvalue() + step));
            sp.setVvalue(newVvalue);
            event.consume();
        });
    }

    private boolean containsScrollPane(Node node) {
        if (node instanceof ScrollPane) return true;
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                if (containsScrollPane(child)) return true;
            }
        }
        return false;
    }

    /**
     * Wires the Apple-style rail motion: a single highlight pill that springs to the selected
     * destination (like an iOS tab bar) and a subtle spring press-scale on every destination.
     * The pill is added in code, is unmanaged (never disturbs the rail layout),
     * mouse-transparent (never blocks clicks or keyboard focus) and sits behind
     * the destination buttons. Failure here must never break shell setup.
     */
    private void setupNavRailMotion() {
        try {
            if (navHighlightPill != null) return;
            ScrollPane railScroll = findRailScrollPane();
            if (!(railScroll != null && railScroll.getContent() instanceof VBox buttonsBox)) return;
            ToggleGroup group = navDashboard.getToggleGroup();
            if (group == null) return;

            Region pill = new Region();
            pill.getStyleClass().add("app-shell-nav-highlight");
            pill.setManaged(false);
            pill.setMouseTransparent(true);
            pill.setVisible(false);
            pill.setStyle("-fx-background-color: -md-sys-color-secondary-container;"
                    + " -fx-background-radius: 14px; -fx-background-insets: 0;");
            // Painted first => renders behind every destination button (their backgrounds are
            // transparent, so the pill shows through like an Apple tab highlight). It lives
            // inside the scrolled content, so it rides along automatically when the rail scrolls.
            buttonsBox.getChildren().add(0, pill);
            navHighlightPill = pill;

            // Pill size is spring-driven through plain properties; resize applies them.
            pillWidth.addListener((obs, ov, nv) -> navHighlightPill.resize(nv.doubleValue(), pillHeight.get()));
            pillHeight.addListener((obs, ov, nv) -> navHighlightPill.resize(pillWidth.get(), nv.doubleValue()));

            for (Toggle toggle : group.getToggles()) {
                if (toggle instanceof ToggleButton button) {
                    // Physical press feedback on every destination (transform-only spring).
                    MotionUtil.addPressScale(button, 0.96);
                    // Geometry changes (rail width toggle, window resize, font metrics)
                    // re-target the pill without touching selection state.
                    button.layoutBoundsProperty().addListener((obs, ov, nv) -> {
                        if (pillPlaced && button.isSelected()) {
                            moveNavPill(button, true);
                        }
                    });
                }
            }
            group.selectedToggleProperty().addListener((obs, oldToggle, newToggle) -> {
                if (newToggle instanceof ToggleButton button) {
                    moveNavPill(button, true);
                }
            });
            if (group.getSelectedToggle() instanceof ToggleButton selected) {
                moveNavPill(selected, false);
            }
        } catch (Exception e) {
            System.err.println("Nav rail motion setup skipped: " + e.getMessage());
        }
    }

    private ScrollPane findRailScrollPane() {
        if (navigationRail.lookup(".rail-scroll-pane") instanceof ScrollPane sp) return sp;
        for (Node child : navigationRail.getChildrenUnmodifiable()) {
            if (child instanceof ScrollPane sp) return sp;
        }
        return null;
    }

    /**
     * Moves the highlight pill to the given destination. The first placement snaps (a pill
     * flying in from nowhere looks broken); every later move springs there with the soft
     * Apple settle tuning, preserving in-flight velocity when retargeted mid-morph.
     */
    private void moveNavPill(ToggleButton target, boolean animate) {
        Region pill = navHighlightPill;
        if (pill == null || target == null) return;
        Bounds bounds = target.getLayoutBounds();
        if (bounds.getWidth() <= 0 || bounds.getHeight() <= 0) return; // not laid out yet

        // Pill and buttons share the same parent container, so the button's layout
        // coordinates are already in the pill's coordinate space.
        double x = target.getLayoutX();
        double y = target.getLayoutY();
        double w = bounds.getWidth();
        double h = bounds.getHeight();

        // Retarget guard: an identical button with identical geometry must never restart the
        // springs. A pathological listener feedback (geometry change -> retarget -> geometry
        // change) would otherwise keep a spring alive forever, repainting the whole scene
        // every frame. Real geometry changes (rail toggle, window resize) still retarget.
        if (animate && pillPlaced && target == lastPillTarget
                && lastX == x && lastY == y && lastW == w && lastH == h) {
            return;
        }
        lastPillTarget = target;
        lastX = x;
        lastY = y;
        lastW = w;
        lastH = h;

        if (animate && pillPlaced) {
            pill.setVisible(true);
            SpringAnimation.animate(pill.translateXProperty(), x, MotionTokens.chromeSettle(), null);
            SpringAnimation.animate(pill.translateYProperty(), y, MotionTokens.chromeSettle(), null);
            SpringAnimation.animate(pillWidth, w, MotionTokens.chromeSettle(), null);
            SpringAnimation.animate(pillHeight, h, MotionTokens.chromeSettle(), null);
        } else {
            SpringAnimation.stop(pill.translateXProperty());
            SpringAnimation.stop(pill.translateYProperty());
            SpringAnimation.stop(pillWidth);
            SpringAnimation.stop(pillHeight);
            pill.setVisible(true);
            pill.setTranslateX(x);
            pill.setTranslateY(y);
            pillWidth.set(w);
            pillHeight.set(h);
            pillPlaced = true;
        }
    }

    private void initCommandPalette() {
        commandPalette.registerAction(I18n.tr("shell.palette.group.screens"), I18n.tr("shell.palette.01.title"), I18n.tr("shell.palette.01.subtitle"), "person", () -> {
            // Gates enabled: re-open the real login gate (same flow as sign-out). Otherwise the
            // in-shell Authentication Vault screen stays available.
            if (launchGates) {
                launchGate().showLoginGate();
            } else {
                loadScreen(Screen.LOGIN);
            }
        });
        commandPalette.registerAction(I18n.tr("shell.palette.group.screens"), I18n.tr("shell.palette.02.title"), I18n.tr("shell.palette.02.subtitle"), "home", () -> loadScreen(Screen.DASHBOARD));
        commandPalette.registerAction(I18n.tr("shell.palette.group.screens"), I18n.tr("shell.palette.03.title"), I18n.tr("shell.palette.03.subtitle"), "group", () -> loadScreen(Screen.CUSTOMER_LIST));
        commandPalette.registerAction(I18n.tr("shell.palette.group.screens"), I18n.tr("shell.palette.04.title"), I18n.tr("shell.palette.04.subtitle"), "person", () -> loadScreen(Screen.CUSTOMER_PROFILE));
        commandPalette.registerAction(I18n.tr("shell.palette.group.screens"), I18n.tr("shell.palette.05.title"), I18n.tr("shell.palette.05.subtitle"), "favorite", () -> loadScreen(Screen.MEDICAL_PROFILE));
        commandPalette.registerAction(I18n.tr("shell.palette.group.screens"), I18n.tr("shell.palette.06.title"), I18n.tr("shell.palette.06.subtitle"), "stats", () -> loadScreen(Screen.PROGRESS));
        commandPalette.registerAction(I18n.tr("shell.palette.group.screens"), I18n.tr("shell.palette.07.title"), I18n.tr("shell.palette.07.subtitle"), "person", () -> loadScreen(Screen.TRAINER_LIST));
        commandPalette.registerAction(I18n.tr("shell.palette.group.screens"), I18n.tr("shell.palette.08.title"), I18n.tr("shell.palette.08.subtitle"), "person", () -> loadScreen(Screen.TRAINER_PROFILE));
        commandPalette.registerAction(I18n.tr("shell.palette.group.screens"), I18n.tr("shell.palette.09.title"), I18n.tr("shell.palette.09.subtitle"), "calendar", () -> loadScreen(Screen.AVAILABILITY));
        commandPalette.registerAction(I18n.tr("shell.palette.group.screens"), I18n.tr("shell.palette.10.title"), I18n.tr("shell.palette.10.subtitle"), "stats", () -> loadScreen(Screen.WORKOUT));
        commandPalette.registerAction(I18n.tr("shell.palette.group.screens"), I18n.tr("shell.palette.12.title"), I18n.tr("shell.palette.12.subtitle"), "calendar", () -> loadScreen(Screen.SCHEDULE));
        commandPalette.registerAction(I18n.tr("shell.palette.group.screens"), I18n.tr("shell.palette.13.title"), I18n.tr("shell.palette.13.subtitle"), "settings", () -> loadScreen(Screen.EQUIPMENT));
        commandPalette.registerAction(I18n.tr("shell.palette.group.screens"), I18n.tr("shell.palette.14.title"), I18n.tr("shell.palette.14.subtitle"), "home", () -> loadScreen(Screen.GYM_FLOOR_MAP));
        commandPalette.registerAction(I18n.tr("shell.palette.group.screens"), I18n.tr("shell.palette.15.title"), I18n.tr("shell.palette.15.subtitle"), "check", () -> loadScreen(Screen.ATTENDANCE));
        commandPalette.registerAction(I18n.tr("shell.palette.group.screens"), I18n.tr("shell.palette.16.title"), I18n.tr("shell.palette.16.subtitle"), "favorite", () -> loadScreen(Screen.MEMBERSHIP));
        commandPalette.registerAction(I18n.tr("shell.palette.group.screens"), I18n.tr("shell.palette.17.title"), I18n.tr("shell.palette.17.subtitle"), "money", () -> loadScreen(Screen.PAYMENT));
        commandPalette.registerAction(I18n.tr("shell.palette.group.screens"), I18n.tr("shell.palette.18.title"), I18n.tr("shell.palette.18.subtitle"), "settings", () -> loadScreen(Screen.STAFF));
        // Deferred one pulse so the lookup runs with the shell fully attached (same pattern as
        // the rail scroll-pane lookup above); a missed lookup simply keeps the plain card.
        javafx.application.Platform.runLater(this::applyCommandPaletteGlass);
    }

    /**
     * Moves the command palette's floating card onto a real liquid glass surface (Apple iOS 26):
     * the card node is re-parented into a REGULAR interactive {@link M3GlassPane} (RECT, 16px
     * corners) that takes the card's exact place in the palette, and the card's opaque
     * surface-container fill plus outline border are cleared — Apple's rule that glass never
     * sits on an opaque background. The palette's own show/close choreography, keyboard handling
     * and search wiring all keep animating the same card node, so nothing behavioral changes.
     *
     * <p>Deliberately NOT glassified: the docked top app bar and navigation rail. Apple reserves
     * glass for chrome that floats OVER content; the shell's BorderPane-docked bar and rail never
     * overlap page content, so glass there would have nothing to refract and would only add a
     * backdrop capture cost. Glass stays on the one truly floating chrome surface this shell owns.
     *
     * <p>Defensive by construction: every step is guarded and any failure leaves the palette
     * untouched with its normal opaque card — glass chrome must never break a working control.
     */
    private void applyCommandPaletteGlass() {
        try {
            Node card = commandPalette.lookup(".m3-command-palette-card");
            // The palette card is an M3Card (a Region); glass needs its max-size constraints,
            // which live on Region, not Node.
            if (!(card instanceof javafx.scene.layout.Region cardRegion
                    && card.getParent() instanceof javafx.scene.layout.Pane paletteRoot)) {
                System.err.println("Command palette glass: card node not found — plain card kept.");
                return;
            }
            int index = paletteRoot.getChildren().indexOf(card);
            if (index < 0) {
                return;
            }
            M3GlassPane glass = M3GlassPane.of(new GlassEffectParams()
                    .in(GlassShape.RECT, COMMAND_PALETTE_GLASS_RADIUS)
                    .interactive());
            // Replace-then-reparent: the glass takes the card's slot first (so no child index
            // shifts underneath us), then the card moves into the glass's content box.
            paletteRoot.getChildren().set(index, glass);
            glass.setContent(card);
            // The card's own paint moves onto the glass (inline style outranks the m3fx.css
            // rule that fills .m3-command-palette-card). Only color properties are cleared —
            // the palette's spacing/padding stay authoritative.
            card.setStyle("-fx-background-color: transparent; -fx-border-color: transparent;");
            // The palette enters/exits by animating the card (fade + rise, MotionUtil.enter/exit);
            // mirror the card's opacity onto the glass so the surface materializes and dissolves
            // together with its content. Transforms stay on the card, untouched.
            glass.opacityProperty().bind(card.opacityProperty());
            // Preserve the original placement constraints (they live on the child node).
            if (StackPane.getAlignment(card) != null) {
                StackPane.setAlignment(glass, StackPane.getAlignment(card));
            }
            if (StackPane.getMargin(card) != null) {
                StackPane.setMargin(glass, StackPane.getMargin(card));
            }
            glass.setMaxSize(cardRegion.getMaxWidth(), cardRegion.getMaxHeight());
        } catch (Throwable t) {
            System.err.println("Command palette glass skipped: " + t);
        }
    }

    /**
     * The manual rail toggle. At medium/expanded widths it flips collapsed/expanded and
     * records the user override (which wins over the width class default until the class
     * changes). At compact width there is no rail — the top-bar menu button opens the compact
     * overflow menu instead.
     */
    public void onToggleRail() {
        if (widthClass == WindowSizeClass.COMPACT) {
            openCompactMoreMenu();
            return;
        }
        applyRailCollapsed(!railCollapsed);
        railOverride = railCollapsed;
    }

    /**
     * Applies the collapsed/expanded visuals to the rail (the existing `.collapsed` CSS class,
     * icon-only content display, split-button swap, spring-animated width). Reused by both the
     * manual toggle and the responsive width-class defaults.
     */
    private void applyRailCollapsed(boolean collapsed) {
        railCollapsed = collapsed;
        double targetWidth = collapsed ? 80.0 : 220.0;

        if (collapsed) {
            if (!navigationRail.getStyleClass().contains("collapsed")) {
                navigationRail.getStyleClass().add("collapsed");
            }
            for (ToggleButton btn : navButtons) {
                btn.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
                btn.setAlignment(Pos.CENTER);
            }
            globalActionSplitBtn.setVisible(false);
            globalActionSplitBtn.setManaged(false);
            if (collapsedActionBtn != null) {
                collapsedActionBtn.setVisible(true);
                collapsedActionBtn.setManaged(true);
            }
        } else {
            navigationRail.getStyleClass().remove("collapsed");
            if (collapsedActionBtn != null) {
                collapsedActionBtn.setVisible(false);
                collapsedActionBtn.setManaged(false);
            }
            globalActionSplitBtn.setVisible(true);
            globalActionSplitBtn.setManaged(true);
        }

        if (navigationRail.getScene() != null) {
            SpringAnimation.animate(navigationRail.prefWidthProperty(), targetWidth, SpringAnimation.FAST, () -> {
                navigationRail.setPrefWidth(targetWidth);
                if (!railCollapsed) {
                    for (ToggleButton btn : navButtons) {
                        btn.setContentDisplay(ContentDisplay.LEFT);
                        btn.setAlignment(Pos.CENTER_LEFT);
                    }
                }
                javafx.application.Platform.runLater(() -> {
                    if (navHighlightPill != null && lastPillTarget != null) {
                        moveNavPill(lastPillTarget, false);
                    }
                });
            });
        } else {
            navigationRail.setPrefWidth(targetWidth);
            if (!railCollapsed) {
                for (ToggleButton btn : navButtons) {
                    btn.setContentDisplay(ContentDisplay.LEFT);
                    btn.setAlignment(Pos.CENTER_LEFT);
                }
            }
            if (navHighlightPill != null && lastPillTarget != null) {
                moveNavPill(lastPillTarget, false);
            }
        }
    }

    /**
     * Publishes the signed-in identity from the real login gate (rule 16): the user chip shows
     * the account's full name and role. Before any sign-in the chip reads "Not signed in", so
     * the chrome never names an account nobody authenticated. The identity is also
     * stored so screen controllers can read it (C7's staff screen renders it in its viewer
     * badge) without re-deriving it from the database.
     */
    public void setSignedInUser(String fullName, StaffRole role) {
        String name = fullName == null || fullName.isBlank() ? I18n.tr("shell.user.fallback") : fullName;
        signedInName = name;
        signedInRole = role == null ? StaffRole.STAFF : role;
        renderSignedInUser();
        // Rule 15: the screens that have to answer "may this viewer see that" read the operator
        // from here, so the session is published the moment the gate authenticates it.
        com.gym.ui.SessionContext.signedIn(name, signedInRole);
    }

    /**
     * Signs the current account out of the shell chrome: the chip returns to the not-signed-in
     * state and the stored identity is dropped, so the sign-in screen that follows never sits
     * under the previous operator's name and role.
     */
    public void clearSignedInUser() {
        signedInName = null;
        signedInRole = null;
        renderSignedInUser();
    }

    /** The signed-in account's full name, or null when no gate sign-in has happened yet. */
    public String getSignedInName() {
        return signedInName;
    }

    /** The signed-in account's role, or null when no gate sign-in has happened yet. */
    public StaffRole getSignedInRole() {
        return signedInRole;
    }

    public void onOpenCommandPalette() {
        commandPalette.show();
    }

    /**
     * I18n: flips English ↔ العربية, mirrors the whole scene (RTL for Arabic) and reloads the
     * current screen so every {@code tr()} string re-reads in the new language. The rail and
     * top-bar labels re-translate through the same re-render.
     */
    private void onToggleLanguage() {
        boolean toArabic = !com.gym.ui.I18n.isRtl();
        com.gym.ui.I18n.setLocale(toArabic
                ? java.util.Locale.forLanguageTag("ar") : java.util.Locale.ENGLISH);
        rootShellPane.setNodeOrientation(com.gym.ui.I18n.nodeOrientation());
        com.gym.ui.I18n.applyFontFamily(rootShellPane);
        langChip.setText(I18n.tr("shell.lang.target"));
        // The chrome's own copy is built once, from the bundle that was loaded at startup: the
        // rail buttons, the app-bar title, the user chip and the compact bar's destinations kept
        // the previous language after a switch while the screen itself re-read every string. They
        // are re-set from the same keys the markup uses.
        navDashboard.setText(I18n.tr("shell.rail.dashboard"));
        navCustomers.setText(I18n.tr("shell.rail.members"));
        navTrainers.setText(I18n.tr("shell.rail.trainers"));
        navSchedule.setText(I18n.tr("shell.rail.schedule"));
        navMemberships.setText(I18n.tr("shell.rail.plans"));
        navEquipment.setText(I18n.tr("shell.rail.equipment"));
        navAttendance.setText(I18n.tr("shell.rail.attendance"));
        navPayments.setText(I18n.tr("shell.rail.finance"));
        navStaff.setText(I18n.tr("shell.rail.staff"));
        navHelp.setText(I18n.tr("shell.rail.help"));
        // The compact bar's labels travel with its destinations, so the bar is rebuilt from the
        // bundle. setDestinations rebuilds the buttons in place and keeps the selected index, so
        // the same node stays where the layout put it and its selection listener stays attached.
        if (navBar != null) {
            navBar.setDestinations(compactDestinations());
        }
        renderTopBarTitle();
        renderSignedInUser();
        if (currentScreen != null) {
            loadScreen(currentScreen);
        }
        showShellStatus(com.gym.ui.I18n.isRtl()
                ? I18n.tr("shell.status.language.ar") : I18n.tr("shell.status.language.en"));
    }

    /**
     * The appearance menu behind the top bar's tune button. Its three settings used to be three
     * identical switches with no visible name; every row here says what it is and what it is set
     * to, and drives the same call the bare switch did:
     * <ul>
     *   <li><b>Reduce motion</b> → {@link MotionTokens#setReducedMotion}: springs snap,
     *       transitions become short fades.</li>
     *   <li><b>Motion scheme</b> → {@link MotionTokens#setMotionScheme}: standard springs settle
     *       without a bounce, expressive springs bounce.</li>
     *   <li><b>Theme</b> → {@link ThemeManager#select}: the same dark/light choice Settings lists,
     *       so the two can never disagree.</li>
     * </ul>
     * The menu is rebuilt on every open, so it always shows the values in force.
     */
    private void openAppearanceMenu() {
        M3Menu menu = new M3Menu();

        M3Switch reduceMotion = new M3Switch(MotionTokens.isReducedMotion());
        reduceMotion.setAccessibleText(I18n.tr("shell.appearance.reduceMotion"));
        reduceMotion.selectedProperty().addListener((obs, o, on) ->
                MotionTokens.setReducedMotion(on));
        menu.customItem(appearanceRow(new Label(I18n.tr("shell.appearance.reduceMotion")),
                reduceMotion), false);

        boolean standard = MotionTokens.getMotionScheme() == MotionTokens.MotionScheme.STANDARD;
        M3Switch scheme = new M3Switch(standard);
        Label schemeLabel = new Label(schemeText(standard));
        scheme.setAccessibleText(schemeText(standard));
        scheme.selectedProperty().addListener((obs, o, nowStandard) -> {
            MotionTokens.setMotionScheme(nowStandard
                    ? MotionTokens.MotionScheme.STANDARD
                    : MotionTokens.MotionScheme.EXPRESSIVE);
            schemeLabel.setText(schemeText(nowStandard));
            scheme.setAccessibleText(schemeText(nowStandard));
        });
        menu.customItem(appearanceRow(schemeLabel, scheme), false);

        boolean dark = ThemeManager.current() != null && ThemeManager.current().dark();
        M3Switch theme = new M3Switch(dark);
        Label themeLabel = new Label(themeText(dark));
        theme.setAccessibleText(themeText(dark));
        theme.selectedProperty().addListener((obs, o, nowDark) -> {
            ThemeManager.select(nowDark ? AppTheme.DARK : AppTheme.LIGHT);
            themeLabel.setText(themeText(nowDark));
            theme.setAccessibleText(themeText(nowDark));
        });
        menu.customItem(appearanceRow(themeLabel, theme), false);

        menu.showBelow(appearanceButton);
    }

    /** One appearance row: the setting's name on the left, its switch on the right. */
    private static HBox appearanceRow(Label label, M3Switch control) {
        label.getStyleClass().add("appearance-row-label");
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox row = new HBox(label, gap, control);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setSpacing(16);
        row.setMinWidth(260);
        row.getStyleClass().add("appearance-row");
        return row;
    }

    private static String schemeText(boolean standard) {
        return I18n.tr(standard
                ? "shell.appearance.scheme.standard"
                : "shell.appearance.scheme.expressive");
    }

    private static String themeText(boolean dark) {
        return I18n.tr(dark ? "shell.appearance.theme.dark" : "shell.appearance.theme.light");
    }

    public void onOpenUserMenu() {
        onNavStaff();
    }

    public void onLogout() {
        // Signing out drops the identity either way, so the next sign-in starts from a chrome
        // that names nobody rather than the account that just left.
        clearSignedInUser();
        // The operator is gone: drop the published session before anything else can read it.
        com.gym.ui.SessionContext.signedOut();
        // Real runs: sign out into the Apple-style login gate. Tests / gates-disabled runs keep
        // the original behavior (load the in-shell Authentication Vault screen).
        if (launchGates) {
            launchGate().showLoginGate();
        } else {
            loadScreen(Screen.LOGIN);
        }
    }

    public void onFastCheckIn() {
        loadScreen(Screen.ATTENDANCE);
    }

    public void onNavDashboard() {
        loadScreen(Screen.DASHBOARD);
    }

    public void onNavCustomers() {
        loadScreen(Screen.CUSTOMER_LIST);
    }

    public void onNavTrainers() {
        loadScreen(Screen.TRAINER_LIST);
    }

    public void onNavSchedule() {
        loadScreen(Screen.SCHEDULE);
    }

    public void onNavMemberships() {
        loadScreen(Screen.MEMBERSHIP);
    }

    public void onNavEquipment() {
        loadScreen(Screen.EQUIPMENT);
    }

    public void onNavAttendance() {
        loadScreen(Screen.ATTENDANCE);
    }

    public void onNavPayments() {
        loadScreen(Screen.PAYMENT);
    }

    public void onNavStaff() {
        loadScreen(Screen.STAFF);
    }

    /** The Settings destination: appearance and the other app-level choices. */
    public void onNavSettings() {
        loadScreen(Screen.SETTINGS);
    }

    /**
     * The Documentation destination: a real about-and-help dialog (keyboard shortcuts, the
     * seeded admin credentials from the login hint, version, and where the business rules
     * live) — no navigation to a random screen. The rail destination itself stays selected so
     * the highlight pill lands on Documentation.
     */
    public void onNavHelp() {
        M3Overlay overlay = shellOverlay();
        if (overlay == null) {
            showShellStatus(I18n.tr("shell.status.helpWindow"));
            return;
        }
        M3Button close = M3Button.text(I18n.tr("shell.dialog.close"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("shell.dialog.help.title"), helpContent(), close);
        close.setOnAction(e -> dialog.hide());
        dialog.setDefaultAction(close::activate);
        overlay.showDialog(dialog);
    }

    /** The shell's lazily-created overlay host, or null when there is no scene yet. */
    private M3Overlay shellOverlay() {
        if (!(rootShellPane.getScene() != null
                && rootShellPane.getScene().getRoot() instanceof javafx.scene.layout.Pane sceneRoot)) {
            return null;
        }
        if (shellFeedback == null) {
            shellFeedback = new M3Overlay();
        }
        if (!sceneRoot.getChildren().contains(shellFeedback)) {
            sceneRoot.getChildren().add(shellFeedback);
        }
        return shellFeedback;
    }

    /**
     * The help dialog's content: keyboard shortcuts, version, where the business rules live, and
     * the seeded demo logins only when the demo flag is on. Those logins are real working
     * passwords the seeder writes into every empty database, so a shipped build must not print
     * them; {@code -Dgym.demoCredentials=true} is the explicit ask for the hint.
     */
    private VBox helpContent() {
        Label shortcuts = new Label(I18n.tr("shell.help.keyboard"));
        shortcuts.getStyleClass().add("title-medium");
        Label about = new Label(I18n.tr("shell.help.about"));
        about.getStyleClass().add("title-medium");

        List<Node> rows = new ArrayList<>();
        rows.add(shortcuts);
        rows.add(helpRow("keyboard", I18n.tr("shell.help.keys.palette"), I18n.tr("shell.help.palette.support")));
        rows.add(helpRow("keyboard_arrow_down", I18n.tr("shell.help.keys.arrows"), I18n.tr("shell.help.arrows.support")));
        rows.add(helpRow("check", I18n.tr("shell.help.keys.confirm"), I18n.tr("shell.help.confirm.support")));
        if (com.gym.GymApp.SHOW_DEMO_CREDENTIALS) {
            Label accounts = new Label(I18n.tr("shell.help.accounts"));
            accounts.getStyleClass().add("title-medium");
            rows.add(accounts);
            rows.add(helpRow("person", I18n.tr("shell.help.keys.admin"), I18n.tr("shell.help.admin.support")));
            rows.add(helpRow("info", I18n.tr("shell.help.keys.oldstaff"), I18n.tr("shell.help.oldstaff.support")));
        }
        rows.add(about);
        rows.add(helpRow("star", I18n.tr("shell.help.keys.product"), I18n.tr("shell.help.version.support")));
        rows.add(helpRow("event", I18n.tr("shell.help.keys.rules"), I18n.tr("shell.help.rules.support")));

        VBox box = new VBox(8, rows.toArray(new Node[0]));
        box.setPrefWidth(420);
        return box;
    }

    /** One two-line help row with a leading icon (same pattern as the screen-level lists). */
    private M3ListItem helpRow(String symbol, String headline, String supporting) {
        M3ListItem item = new M3ListItem(headline, supporting, M3ListItem.TWO_LINES);
        item.setLeading(M3Icon.symbol(symbol));
        return item;
    }
}
