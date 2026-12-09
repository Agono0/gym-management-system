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
import io.m3fx.controls.effect.M3PulseBeacon;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.iconbutton.IconButtonVariant;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.internal.MotionUtil;
import io.m3fx.controls.internal.SpringAnimation;
import io.m3fx.controls.layout.WindowSizeClass;
import io.m3fx.controls.menu.M3Menu;
import io.m3fx.controls.nav.M3NavDestination;
import io.m3fx.controls.nav.M3NavigationBar;
import io.m3fx.controls.nav.M3NavigationRail;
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

public class AppShellController implements ScreenController {

    public static final String SHELL_CONTROLLER_KEY = "appShellController";


    private Region navHighlightPill;
    private boolean pillPlaced;
    private ToggleButton lastPillTarget;
    private double lastX, lastY, lastW, lastH;
    private final SimpleDoubleProperty pillWidth = new SimpleDoubleProperty();
    private final SimpleDoubleProperty pillHeight = new SimpleDoubleProperty();

    private M3IconButton collapsedActionBtn;
    private final List<ToggleButton> navButtons = new ArrayList<>();
    private boolean railCollapsed = false;

    private M3NavigationBar navBar;
    private int compactPrimaryIndex;
    private WindowSizeClass widthClass = WindowSizeClass.EXPANDED;
    private boolean largeWindow;
    private boolean xlWindow;
    private Boolean railOverride;
    private static final String[] COMPACT_PRIMARY_KEYS = {
        "navDashboard", "navCustomers", "navTrainers", "navSchedule"};

    private LaunchGateController launchGate;

    private final boolean launchGates;

    private Object lastLoadedController;

    private io.m3fx.controls.status.M3StatusBar statusBar;

    @FXML private StackPane viewRoot;
    @FXML private BorderPane rootShellPane;
    @FXML private M3TopAppBar topAppBar;
    @FXML private M3IconButton railToggleBtn;
    @FXML private HBox topRow;
    @FXML private HBox searchTriggerBar;
    @FXML private HBox telemetryPill;
    @FXML private M3PulseBeacon dbSyncBeacon;
    @FXML private Label dbStatusLabel;
    @FXML private M3IconButton appearanceButton;
    @FXML private M3Chip langChip;
    private Screen currentScreen;
    @FXML private M3Chip userRoleChip;
    @FXML private Label shortcutBadge;
    private String signedInName;
    private StaffRole signedInRole;
    @FXML private M3IconButton logoutBtn;

    @FXML private M3NavigationRail navigationRail;
    @FXML private M3SplitButton globalActionSplitBtn;
    @FXML private ToggleButton navDashboard;
    @FXML private ToggleButton navCustomers;
    @FXML private ToggleButton navTrainers;
    @FXML private ToggleButton navSchedule;
    @FXML private ToggleButton navAvailability;
    @FXML private ToggleButton navMemberships;
    @FXML private ToggleButton navEquipment;
    @FXML private ToggleButton navAttendance;
    @FXML private ToggleButton navPayments;
    @FXML private ToggleButton navStaff;
    @FXML private ToggleButton navSettings;

    private static final double TOAST_GAP = 24;
    private static final double COMPACT_NAV_HEIGHT = 80;

    @FXML private StackPane contentArea;
    @FXML private M3CommandPalette commandPalette;
    @FXML private StackPane feedbackToast;

    public AppShellController() {
        this(false);
    }

    public AppShellController(boolean launchGates) {
        this.launchGates = launchGates;
        viewRoot = FxmlSupport.load(this, "app-shell");
        wireView();
        initialize();
    }

    private void wireView() {
        installStatusBar();
        topAppBar.setPrefHeight(64.0);
        Label shellTitle = (Label) topAppBar.lookup(".m3-top-app-bar-title");
        if (shellTitle != null) {
            shellTitle.setMinWidth(0);
        }
        railToggleBtn.setOnAction(e -> onToggleRail());
        searchTriggerBar.setOnMouseClicked(e -> onOpenCommandPalette());
        searchTriggerBar.addEventHandler(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ENTER
                    || e.getCode() == javafx.scene.input.KeyCode.SPACE) {
                onOpenCommandPalette();
                e.consume();
            }
        });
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
        navAvailability.setOnAction(e -> onNavAvailability());
        navMemberships.setOnAction(e -> onNavMemberships());
        navEquipment.setOnAction(e -> onNavEquipment());
        navAttendance.setOnAction(e -> onNavAttendance());
        navPayments.setOnAction(e -> onNavPayments());
        navStaff.setOnAction(e -> onNavStaff());
        navSettings.setOnAction(e -> onNavSettings());
        commandPalette.setVisible(false);
        commandPalette.setManaged(false);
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

    private void setupResponsiveChrome() {
        buildCompactNavBar();
        rootShellPane.widthProperty().addListener((obs, oldWidth, width) -> {
            double w = width.doubleValue();
            if (w <= 0) {
                return;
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
                railOverride = null;
            }
            applyResponsiveChrome();
        });
    }

    private void applyResponsiveChrome() {
        boolean compact = widthClass == WindowSizeClass.COMPACT;
        boolean medium = widthClass == WindowSizeClass.MEDIUM;
        navigationRail.setVisible(!compact);
        navigationRail.setManaged(!compact);
        if (compact) {
            rootShellPane.setBottom(navBar);
            StackPane.setMargin(feedbackToast, new Insets(0, 0,
                    Math.max(COMPACT_NAV_HEIGHT, navBar.prefHeight(-1)) + TOAST_GAP, 0));
        } else {
            rootShellPane.setBottom(null);
            StackPane.setMargin(feedbackToast, new Insets(0, 0, TOAST_GAP, 0));
            boolean collapsed = railOverride != null ? railOverride : medium;
            applyRailCollapsed(collapsed);
        }
        boolean expanded = !compact && !medium;
        searchTriggerBar.setVisible(expanded);
        searchTriggerBar.setManaged(expanded);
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
        boolean large = widthClass == WindowSizeClass.EXPANDED && largeWindow;
        shortcutBadge.setVisible(large);
        shortcutBadge.setManaged(large);
        boolean longTitle = expanded && xlWindow;
        topRow.setPadding(new Insets(0, 16, 0, longTitle ? 440 : 200));
        topAppBar.setTitle(!longTitle ? I18n.tr("shell.title.short") : I18n.tr("shell.title.long"));
        contentArea.setPadding(largeWindow && !compact ? new Insets(0, 12, 0, 12) : Insets.EMPTY);
    }

    private void renderTopBarTitle() {
        boolean longTitle = widthClass == WindowSizeClass.EXPANDED && xlWindow;
        topAppBar.setTitle(longTitle ? I18n.tr("shell.title.long") : I18n.tr("shell.title.short"));
    }

    private void renderSignedInUser() {
        String name = com.gym.ui.SessionContext.name();
        StaffRole role = com.gym.ui.SessionContext.role();
        if (role == null) {
            userRoleChip.setText(I18n.tr("shell.user.signedOut"));
            return;
        }
        userRoleChip.setText(I18n.tr("shell.user.chip",
                name == null ? I18n.tr("shell.user.fallback") : name,
                role));
    }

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

    private void onCompactNavSelected(int index) {
        if (index >= 0 && index < COMPACT_PRIMARY_KEYS.length) {
            compactPrimaryIndex = index;
            fireRailButton(COMPACT_PRIMARY_KEYS[index]);
            return;
        }
        openCompactMoreMenu();
    }

    private void openCompactMoreMenu() {
        M3Menu menu = new M3Menu();
        menu.item(I18n.tr("shell.rail.availability"), M3Icon.symbol("event_available"), () -> navigateFromCompact("navAvailability"));
        menu.item(I18n.tr("shell.rail.plans"), M3Icon.symbol("star"), () -> navigateFromCompact("navMemberships"));
        menu.item(I18n.tr("shell.rail.equipment"), M3Icon.symbol("fitness_center"), () -> navigateFromCompact("navEquipment"));
        menu.item(I18n.tr("shell.rail.attendance"), M3Icon.symbol("assignment_turned_in"), () -> navigateFromCompact("navAttendance"));
        menu.item(I18n.tr("shell.rail.finance"), M3Icon.symbol("credit_card"), () -> navigateFromCompact("navPayments"));
        menu.item(I18n.tr("shell.rail.staff"), M3Icon.symbol("person"), () -> navigateFromCompact("navStaff"));
        menu.item(I18n.tr("shell.rail.settings"), M3Icon.symbol("settings"), () -> navigateFromCompact("navSettings"));
        menu.popup().setOnHidden(e -> navBar.setSelectedIndex(compactPrimaryIndex));
        ToggleButton moreButton = compactNavBarButton(COMPACT_PRIMARY_KEYS.length);
        if (moreButton != null) {
            menu.showBelow(moreButton);
        }
    }

    private void navigateFromCompact(String railButtonKey) {
        fireRailButton(railButtonKey);
    }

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
        navButtons.add(navAvailability);
        navButtons.add(navMemberships);
        navButtons.add(navEquipment);
        navButtons.add(navAttendance);
        navButtons.add(navPayments);
        navButtons.add(navStaff);
        navButtons.add(navSettings);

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

    public void beginLaunchGates() {
        if (!launchGates) {
            throw new IllegalStateException(
                    "Launch gates were not requested for this shell; construct it with "
                            + "AppShellController(true) from the launcher instead.");
        }
        launchGate().beginLaunchGates();
    }

    public javafx.scene.layout.Region getMorphTarget() {
        return rootShellPane;
    }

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

    private LaunchGateController launchGate() {
        if (launchGate == null) {
            launchGate = new LaunchGateController(this);
        }
        return launchGate;
    }

    public void loadScreen(Screen screen) {
        currentScreen = screen;
        try {
            ScreenController controller = screen.create();
            lastLoadedController = controller;
            Parent view = controller.getRoot();

            if (view instanceof Region region) {
                region.setPrefHeight(Region.USE_COMPUTED_SIZE);
                if (!containsScrollPane(view)) {
                    region.setMinHeight(Region.USE_PREF_SIZE);
                }
            }

            Node page;
            if (containsScrollPane(view)) {
                applySmoothScrolling(view);
                contentArea.getChildren().setAll(view);
                page = view;
            } else {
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

            page.applyCss();

            MotionUtil.enter(page, MotionUtil.MotionDirection.UP, 1.0);
        } catch (Exception e) {
            System.err.println("Failed to load screen " + screen.key() + ": " + e.getMessage());
            e.printStackTrace();
            showShellStatus(I18n.tr("shell.status.loadFailed", screenDisplayName(screen.key())));
        }
    }

    public void openAvailabilityFor(int trainerId) {
        loadScreen(Screen.AVAILABILITY);
        if (lastLoadedController instanceof AvailabilityController availability) {
            availability.focusCoach(trainerId);
        }
    }

    public void openScreenViaRail(String railButtonKey, Screen screen, Consumer<Object> setup) {
        fireRailButton(railButtonKey);
        loadScreen(screen);
        if (setup != null && lastLoadedController != null) {
            setup.accept(lastLoadedController);
        }
    }

    private void fireRailButton(String railButtonKey) {
        ToggleButton button = railButtonByKey(railButtonKey);
        if (button == null || button.isDisabled()) {
            return;
        }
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
        if (wasSelected) {
            button.setSelected(true);
        }
    }

    private ToggleButton railButtonByKey(String railButtonKey) {
        return switch (railButtonKey) {
            case "navDashboard" -> navDashboard;
            case "navCustomers" -> navCustomers;
            case "navTrainers" -> navTrainers;
            case "navSchedule" -> navSchedule;
            case "navAvailability" -> navAvailability;
            case "navMemberships" -> navMemberships;
            case "navEquipment" -> navEquipment;
            case "navAttendance" -> navAttendance;
            case "navPayments" -> navPayments;
            case "navStaff" -> navStaff;
            case "navSettings" -> navSettings;
            default -> null;
        };
    }

    private void installStatusBar() {
        statusBar = new io.m3fx.controls.status.M3StatusBar();
        statusBar.setId("feedbackToastBar");
        statusBar.setMaxWidth(io.m3fx.controls.status.M3StatusBar.FLOATING_MAX_WIDTH);
        statusBar.setMaxHeight(Region.USE_PREF_SIZE);
        feedbackToast.setAlignment(Pos.BOTTOM_CENTER);
        feedbackToast.getChildren().setAll(statusBar);
    }

    private void showShellStatus(String message) {
        statusBar.show(message);
    }

    private static String screenDisplayName(String screenKey) {
        return screenKey;
    }


    private enum DbState { CHECKING, ONLINE, OFFLINE }

    private DbState dbState = DbState.CHECKING;
    private String dbJournalMode;
    private boolean dbProbeInFlight;
    private boolean dbWatchActive;
    private Timeline dbStatusTicker;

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

    private String readJournalMode() throws Exception {
        try (Connection connection = DatabaseConnection.getConnection();
                Statement statement = connection.createStatement();
                ResultSet mode = statement.executeQuery("PRAGMA journal_mode")) {
            return mode.next() ? mode.getString(1) : null;
        }
    }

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

    private void startDbStatusWatch() {
        if (dbStatusTicker == null) {
            dbStatusTicker = new Timeline(new KeyFrame(Duration.seconds(15), event -> refreshDbStatus()));
            dbStatusTicker.setCycleCount(Timeline.INDEFINITE);
        }
        refreshDbStatus();
        dbStatusTicker.playFromStart();
    }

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
            buttonsBox.getChildren().add(0, pill);
            navHighlightPill = pill;

            pillWidth.addListener((obs, ov, nv) -> navHighlightPill.resize(nv.doubleValue(), pillHeight.get()));
            pillHeight.addListener((obs, ov, nv) -> navHighlightPill.resize(pillWidth.get(), nv.doubleValue()));

            for (Toggle toggle : group.getToggles()) {
                if (toggle instanceof ToggleButton button) {
                    MotionUtil.addPressScale(button, 0.96);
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

    private void moveNavPill(ToggleButton target, boolean animate) {
        Region pill = navHighlightPill;
        if (pill == null || target == null) return;
        Bounds bounds = target.getLayoutBounds();
        if (bounds.getWidth() <= 0 || bounds.getHeight() <= 0) return;

        double x = target.getLayoutX();
        double y = target.getLayoutY();
        double w = bounds.getWidth();
        double h = bounds.getHeight();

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
    }

    public void onToggleRail() {
        if (widthClass == WindowSizeClass.COMPACT) {
            openCompactMoreMenu();
            return;
        }
        applyRailCollapsed(!railCollapsed);
        railOverride = railCollapsed;
    }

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

    public void setSignedInUser(String fullName, StaffRole role) {
        setSignedInUser(null, fullName, role);
    }

    public void setSignedInUser(Integer administratorId, String fullName, StaffRole role) {
        String name = fullName == null || fullName.isBlank() ? I18n.tr("shell.user.fallback") : fullName;
        signedInName = name;
        signedInRole = role == null ? StaffRole.STAFF : role;
        com.gym.ui.SessionContext.signedIn(administratorId, name, signedInRole);
        renderSignedInUser();
    }

    public void clearSignedInUser() {
        signedInName = null;
        signedInRole = null;
        com.gym.ui.SessionContext.signedOut();
        renderSignedInUser();
    }

    public String getSignedInName() {
        return signedInName;
    }

    public StaffRole getSignedInRole() {
        return signedInRole;
    }

    public void onOpenCommandPalette() {
        commandPalette.show();
    }

    public void openQuickCommandForCapture(String query) {
        onOpenCommandPalette();
        commandPalette.getSearchField().setText(query == null ? "" : query);
        Node row = commandPalette.lookup(".m3-command-palette-row");
        if (row == null) {
            return;
        }
        javafx.event.Event.fireEvent(row, new javafx.scene.input.MouseEvent(
                javafx.scene.input.MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0,
                javafx.scene.input.MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null));
    }

    private void onToggleLanguage() {
        boolean toArabic = !com.gym.ui.I18n.isRtl();
        com.gym.ui.I18n.setLocale(toArabic
                ? java.util.Locale.forLanguageTag("ar") : java.util.Locale.ENGLISH);
        rootShellPane.setNodeOrientation(com.gym.ui.I18n.nodeOrientation());
        com.gym.ui.I18n.applyFontFamily(rootShellPane);
        langChip.setText(I18n.tr("shell.lang.target"));
        navDashboard.setText(I18n.tr("shell.rail.dashboard"));
        navCustomers.setText(I18n.tr("shell.rail.members"));
        navTrainers.setText(I18n.tr("shell.rail.trainers"));
        navSchedule.setText(I18n.tr("shell.rail.schedule"));
        navAvailability.setText(I18n.tr("shell.rail.availability"));
        navMemberships.setText(I18n.tr("shell.rail.plans"));
        navEquipment.setText(I18n.tr("shell.rail.equipment"));
        navAttendance.setText(I18n.tr("shell.rail.attendance"));
        navPayments.setText(I18n.tr("shell.rail.finance"));
        navStaff.setText(I18n.tr("shell.rail.staff"));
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
        clearSignedInUser();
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

    public void onNavAvailability() {
        loadScreen(Screen.AVAILABILITY);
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

    public void onNavSettings() {
        loadScreen(Screen.SETTINGS);
    }

}
