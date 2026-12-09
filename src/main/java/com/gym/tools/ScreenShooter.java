package com.gym.tools;

import com.gym.controller.AppShellController;
import com.gym.controller.Screen;
import com.gym.ui.AppTheme;
import com.gym.ui.ThemePalette;
import com.gym.ui.ThemeManager;
import com.gym.ui.ThemePreferences;
import io.m3fx.controls.M3Stylesheets;
import io.m3fx.controls.internal.M3Fonts;
import io.m3fx.core.theme.M3Theme;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.animation.PauseTransition;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import javafx.util.Duration;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class ScreenShooter extends Application {

    private static long screenSettleMs = Long.getLong("shooter.settleMs", 2500L);
    private static final long SHELL_SETTLE_MS = 1_000;

    private static final String[][] TYPE_SCALE = {
        {"headline-large", "32"}, {"headline-medium", "28"}, {"headline-small", "24"},
        {"title-large", "32"}, {"title-medium", "16"}, {"title-small", "14"},
        {"body-large", "16"}, {"body-medium", "14"}, {"body-small", "12"},
        {"label-large", "14"}, {"label-medium", "12"}, {"label-small", "11"}
    };

    private static final String SHELL_DASHBOARD_KEY = "shell-dashboard";
    private static final String APP_SHELL_KEY = "app-shell";
    private static final String ANALYTICS_KEY = "analytics";
    private static final String GALLERY_SHOT_PREFIX = "gallery-";
    private static final String LAUNCH_GATE_KEY = "launch-gate";

    private static final String ICON_SHEET_KEY = "icon-sheet";

    private com.gym.controller.LaunchGateController pendingGate;
    private final List<String> failures = new ArrayList<>();
    private final List<Path> written = new ArrayList<>();
    private Path outDir = Path.of("build", "screens");
    private int[] widths = {1024, 1280, 1600};
    private boolean[] darkFlags = {true, false};
    private List<String> screenFilter = List.of();
    private double textScale = 1.0;

    private int fixedHeight = 0;

    private int heightFor(int width) {
        return fixedHeight > 0 ? fixedHeight : Math.round(width * 0.625f);
    }

    private int trainerId = -1;
    private int trainerTab;
    private int medicalId;

    private boolean sellPicker;
    private boolean sellPickerSelected;
    private boolean bookSlots;
    private String bookSlotsQuery;
    private boolean bookMember;
    private String bookMemberQuery;
    private int dossierId;
    private int customerId;
    private boolean membershipSheet;
    private boolean paletteShowcase;
    private boolean memberDialog;
    private boolean signInAsAdmin;
    private boolean signInAsManager;

    private boolean watchMutations;
    private boolean signInAsStaff;

    private boolean screenCapture;

    private List<String> expectTooltips = List.of();

    private boolean scrollBottom;

    private boolean revealPassword;

    private String lateShotKey;

    private long lateDelayMs = 1500;

    private String paymentLookup;
    private String paymentPick;
    private String customerStanding;
    private String standingSetup;
    private int standingCustomerId;
    private int standingMembershipId;
    private boolean paymentMoved;

    private String attendanceLookup;

    private String quickCommand;

    private String equipmentStatus;

    private String scheduleFilter;

    private String scheduleRange;

    private String sellPlan;

    private String saleBefore;

    private boolean saleBeforeDone;

    private boolean renewMembership;

    private String lateSuffix = "_late";

    private Runnable pendingLateState;

    private List<String> actionScript = List.of();

    private volatile Thread actionWorker;

    private static final long ACTION_JOIN_MS = 60_000L;

    private List<String> expectAfter = List.of();
    private List<String> expectBefore = List.of();

    private List<String> expectText = List.of();
    private List<String> probeIds = List.of();

    private List<String> expectProps = List.of();

    private String focusAfterId = "";

    private static long propWaitMs = 8000L;
    private List<String> expectOnScreen = List.of();
    private List<String> expectCounts = List.of();
    private static final long ACT_NODE_WAIT_MS = 20_000L;

    private String shellScreen;

    private Object pageController;

    private double revenueBeforeSale = Double.NaN;

    private String shotTag;

    private String arabicFace;

    private java.util.function.BooleanSupplier pendingPageReady;

    private String palette;

    private String themeShot;

    private static final String CAPTURE_PASSWORD = "GymPass2026";

    private Runnable pendingPageState;

    private record Capture(String shot, String key, boolean dark, int width) {}

    @Override
    public void start(Stage stage) throws Exception {
        parseArgs(getParameters().getRaw());
        io.m3fx.core.token.MotionTokens.setReducedMotion(true);
        Files.createDirectories(outDir);
        ThemeManager.install(new ThemePreferences(
                Files.createTempFile("screenshooter-preferences-", ".properties")));

        List<Capture> captures = buildCaptures();
        System.out.println("[ScreenShooter] rendering " + captures.size()
                + " captures into " + outDir.toAbsolutePath());

        stage.setOpacity(0);
        stage.show();
        renderNext(stage, captures, 0);
    }

    private void parseArgs(List<String> raw) {
        for (String arg : raw) {
            if (arg.startsWith("--widths=")) {
                widths = parseIntList(arg.substring("--widths=".length()));
            } else if (arg.startsWith("--themes=")) {
                String[] parts = arg.substring("--themes=".length()).split(",");
                darkFlags = new boolean[parts.length];
                for (int i = 0; i < parts.length; i++) {
                    darkFlags[i] = parts[i].trim().equalsIgnoreCase("dark");
                }
            } else if (arg.startsWith("--screens=")) {
                screenFilter = List.of(arg.substring("--screens=".length()).split(","));
            } else if (arg.startsWith("--height=")) {
                fixedHeight = Integer.parseInt(arg.substring("--height=".length()));
            } else if (arg.startsWith("--trainer=")) {
                trainerId = Integer.parseInt(arg.substring("--trainer=".length()));
            } else if (arg.startsWith("--customer=")) {
                customerId = Integer.parseInt(arg.substring("--customer=".length()));
            } else if (arg.equals("--sell-picker")) {
                sellPicker = true;
            } else if (arg.equals("--sell-picker-selected")) {
                sellPicker = true;
                sellPickerSelected = true;
            } else if (arg.equals("--book-member")) {
                bookMember = true;
            } else if (arg.startsWith("--book-member-query=")) {
                bookMember = true;
                bookMemberQuery = arg.substring("--book-member-query=".length());
            } else if (arg.equals("--book-slots")) {
                bookSlots = true;
            } else if (arg.startsWith("--book-slots-query=")) {
                bookSlots = true;
                bookSlotsQuery = arg.substring("--book-slots-query=".length());
            } else if (arg.startsWith("--medical=")) {
                medicalId = Integer.parseInt(arg.substring("--medical=".length()));
            } else if (arg.startsWith("--dossier=")) {
                dossierId = Integer.parseInt(arg.substring("--dossier=".length()));
            } else if (arg.startsWith("--tab=")) {
                trainerTab = Integer.parseInt(arg.substring("--tab=".length()));
            } else if (arg.equals("--membership-sheet")) {
                membershipSheet = true;
            } else if (arg.equals("--palette")) {
                paletteShowcase = true;
            } else if (arg.equals("--member-dialog")) {
                memberDialog = true;
            } else if (arg.equals("--signin-admin")) {
                signInAsAdmin = true;
            } else if (arg.equals("--signin-manager")) {
                signInAsManager = true;
            } else if (arg.equals("--watch-mutations")) {
                watchMutations = true;
            } else if (arg.equals("--signin-staff")) {
                signInAsStaff = true;
            } else if (arg.equals("--screen-capture")) {
                screenCapture = true;
            } else if (arg.startsWith("--expect-tooltip=")) {
                expectTooltips = List.of(arg.substring("--expect-tooltip=".length()).split(","));
            } else if (arg.equals("--scroll-bottom")) {
                scrollBottom = true;
            } else if (arg.equals("--reveal-password")) {
                revealPassword = true;
            } else if (arg.startsWith("--late-shot=")) {
                lateShotKey = arg.substring("--late-shot=".length());
            } else if (arg.startsWith("--late-delay=")) {
                lateDelayMs = Long.parseLong(arg.substring("--late-delay=".length()));
            } else if (arg.startsWith("--act=")) {
                actionScript = List.of(arg.substring("--act=".length()).split(";"));
            } else if (arg.startsWith("--expect-after=")) {
                expectAfter = List.of(arg.substring("--expect-after=".length()).split(","));
            } else if (arg.startsWith("--expect-before=")) {
                expectBefore = List.of(arg.substring("--expect-before=".length()).split(","));
            } else if (arg.startsWith("--probe=")) {
                probeIds = List.of(arg.substring("--probe=".length()).split(","));
            } else if (arg.startsWith("--expect-prop=")) {
                expectProps = List.of(arg.substring("--expect-prop=".length()).split(","));
            } else if (arg.startsWith("--focus-after=")) {
                focusAfterId = arg.substring("--focus-after=".length()).trim();
            } else if (arg.startsWith("--expect-text=")) {
                expectText = List.of(arg.substring("--expect-text=".length()).split(","));
            } else if (arg.startsWith("--expect-on-screen=")) {
                expectOnScreen = List.of(arg.substring("--expect-on-screen=".length()).split(","));
            } else if (arg.startsWith("--expect-count=")) {
                expectCounts = List.of(arg.substring("--expect-count=".length()).split(","));
            } else if (arg.startsWith("--shell-screen=")) {
                shellScreen = arg.substring("--shell-screen=".length()).trim();
            } else if (arg.startsWith("--payment-lookup=")) {
                paymentLookup = arg.substring("--payment-lookup=".length());
            } else if (arg.startsWith("--payment-pick=")) {
                paymentPick = arg.substring("--payment-pick=".length());
            } else if (arg.startsWith("--customer-standing=")) {
                customerStanding = arg.substring("--customer-standing=".length()).trim();
            } else if (arg.startsWith("--standing-setup=")) {
                standingSetup = arg.substring("--standing-setup=".length()).trim();
            } else if ("--payment-move".equals(arg)) {
                paymentMoved = true;

            } else if (arg.startsWith("--attendance-lookup=")) {
                attendanceLookup = arg.substring("--attendance-lookup=".length());
            } else if (arg.startsWith("--quickcommand=")) {
                quickCommand = arg.substring("--quickcommand=".length());
            } else if (arg.startsWith("--equipment-status=")) {
                equipmentStatus = arg.substring("--equipment-status=".length());
            } else if (arg.startsWith("--schedule-filter=")) {
                scheduleFilter = arg.substring("--schedule-filter=".length());
            } else if (arg.startsWith("--schedule-range=")) {
                scheduleRange = arg.substring("--schedule-range=".length());
            } else if (arg.startsWith("--sell-plan=")) {
                sellPlan = arg.substring("--sell-plan=".length());
            } else if (arg.startsWith("--sale-before=")) {
                saleBefore = arg.substring("--sale-before=".length());
            } else if (arg.equals("--renew-membership")) {
                renewMembership = true;
            } else if (arg.startsWith("--shot-tag=")) {
                shotTag = arg.substring("--shot-tag=".length());
            } else if (arg.startsWith("--arabic-face=")) {
                arabicFace = arg.substring("--arabic-face=".length());
            } else if (arg.startsWith("--palette=")) {
                palette = arg.substring("--palette=".length());
            } else if (arg.startsWith("--theme-shot=")) {
                themeShot = arg.substring("--theme-shot=".length());
            } else if (arg.startsWith("--prop-wait=")) {
                propWaitMs = Long.parseLong(arg.substring("--prop-wait=".length()));
            } else if (arg.startsWith("--settle=")) {
                screenSettleMs = Long.parseLong(arg.substring("--settle=".length()));
            } else if (arg.startsWith("--scale=")) {
                textScale = Double.parseDouble(arg.substring("--scale=".length()));
            } else if (arg.startsWith("--lang=")) {
                com.gym.ui.I18n.setLocale(java.util.Locale.forLanguageTag(
                        arg.substring("--lang=".length())));
            } else if (!arg.startsWith("--")) {
                outDir = Path.of(arg);
            }
        }
        if (signInAsAdmin || signInAsManager || signInAsStaff) {
            com.gym.ui.SessionContext.signedIn(signedInName(), signedInRole());
        } else {
            com.gym.ui.SessionContext.signedOut();
        }
    }

    private void resolveStandingMember() {
        try {
            com.gym.ui.Data.ensureReady();
            String wanted = customerStanding.toUpperCase(java.util.Locale.ROOT);
            for (com.gym.model.Customer candidate : new com.gym.dao.CustomerDao().findAll()) {
                if (com.gym.data.MemberLifecycle.standingOf(candidate.getId()).name().equals(wanted)) {
                    standingCustomerId = candidate.getId();
                    break;
                }
            }
            if (standingCustomerId == 0) {
                failures.add("standing — no member currently reads " + wanted);
                return;
            }
            for (com.gym.model.Membership membership : new com.gym.dao.MembershipDao().findAll()) {
                if (membership.getCustomerId() == standingCustomerId
                        && membership.getId() > standingMembershipId) {
                    standingMembershipId = membership.getId();
                }
            }
            System.out.println("[ScreenShooter] standing " + wanted + " is member "
                    + String.format("M-%04d", standingCustomerId)
                    + " agreement " + standingMembershipId);
        } catch (Exception ex) {
            failures.add("standing — could not resolve " + customerStanding + ": " + ex);
        }
    }

    private String signedInName() {
        if (signInAsStaff) {
            return "Omar Adel";
        }
        return signInAsManager ? "Hala Fathy" : "Nour El-Sayed";
    }

    private com.gym.model.StaffRole signedInRole() {
        if (signInAsStaff) {
            return com.gym.model.StaffRole.STAFF;
        }
        return signInAsManager ? com.gym.model.StaffRole.MANAGER : com.gym.model.StaffRole.ADMIN;
    }

    private int[] parseIntList(String csv) {
        String[] parts = csv.split(",");
        int[] result = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            result[i] = Integer.parseInt(parts[i].trim());
        }
        return result;
    }

    private List<Capture> buildCaptures() {
        List<Capture> captures = new ArrayList<>();
        List<String> keys = new ArrayList<>();
        for (Screen screen : Screen.values()) {
            keys.add(screen.key());
        }
        keys.add(SHELL_DASHBOARD_KEY);
        keys.add(ANALYTICS_KEY);
        keys.add(LAUNCH_GATE_KEY);
        keys.add(ICON_SHEET_KEY);

        for (boolean dark : darkFlags) {
            for (int width : widths) {
                for (String key : keys) {
                    if (!screenFilter.isEmpty() && !screenFilter.contains(key)) {
                        continue;
                    }
                    captures.add(new Capture(shotName(key, dark, width), key, dark, width));
                }
            }
        }
        return captures;
    }

    private String shotName(String key, boolean dark, int width) {
        String scaleSuffix = textScale == 1.0 ? "" : "_s" + Math.round(textScale * 100);
        String shot = ANALYTICS_KEY.equals(key) ? GALLERY_SHOT_PREFIX + key
                : (quickCommand != null && APP_SHELL_KEY.equals(key) ? "quickcommand" : key);
        if (themeShot != null) {
            shot = "theme_" + key + "_" + themeShot;
        }
        return shot + stateSuffix(key) + "_" + (dark ? "dark" : "light") + "_w" + width + scaleSuffix;
    }

    private java.time.LocalDate[] parseRangeWindow(String value) {
        String[] parts = value.split(":");
        if (parts.length != 2) {
            return null;
        }
        java.time.LocalDate[] window = new java.time.LocalDate[2];
        for (int i = 0; i < 2; i++) {
            String side = parts[i].trim();
            try {
                window[i] = side.startsWith("+") || side.startsWith("-")
                        ? java.time.LocalDate.now().plusDays(Long.parseLong(side))
                        : java.time.LocalDate.parse(side);
            } catch (NumberFormatException | java.time.format.DateTimeParseException bad) {
                return null;
            }
        }
        return window;
    }

    private String stateSuffix(String key) {
        if (shellScreen != null && APP_SHELL_KEY.equals(key)) {
            return "_" + shellScreen;
        }
        if (paletteShowcase && "app-shell".equals(key)) {
            return "_palette";
        }
        if (memberDialog && "customer-list".equals(key)) {
            return "_dialog";
        }
        if (membershipSheet && "membership".equals(key)) {
            return "_sheet";
        }
        if (scrollBottom && ("availability".equals(key) || "settings".equals(key))) {
            return "_bottom";
        }
        if (revealPassword && "login".equals(key)) {
            return "_revealed";
        }
        if (paymentPick != null && "payment".equals(key)) {
            return "number".equals(paymentPick) ? "_picked_number" : "_picked_name";
        }
        if (paymentMoved && "payment".equals(key)) {
            return "_lookup_number_moved";
        }
        if (paymentLookup != null && "payment".equals(key)) {
            return "number".equals(paymentLookup) ? "_lookup_number" : "_lookup_name";
        }
        if (quickCommand != null && APP_SHELL_KEY.equals(key)) {
            return "_nav";
        }
        if (attendanceLookup != null && "attendance".equals(key)) {
            return "number".equals(attendanceLookup) ? "_lookup_number" : "_lookup_name";
        }
        if (equipmentStatus != null && "equipment".equals(key)) {
            return "_status_after";
        }
        if (scheduleFilter != null && "schedule".equals(key)) {
            return "_filter_" + scheduleFilter.trim().toLowerCase(java.util.Locale.ROOT);
        }
        if (scheduleRange != null && "schedule".equals(key)) {
            return "_range";
        }
        if (customerId > 0 && "customer-profile".equals(key)) {
            return "_member";
        }
        StringBuilder suffix = new StringBuilder();
        if (medicalId > 0 && "medical-profile".equals(key)) {
            suffix.append("_record");
        }
        if (trainerId > 0 && "trainer-profile".equals(key)) {
            suffix.append("_coach");
        }
        if (signInAsAdmin && ("medical-profile".equals(key) || "staff".equals(key))) {
            suffix.append("_signedin");
        }
        return suffix.toString();
    }

    private String typeScaleStylesheet(double scale) throws Exception {
        StringBuilder css = new StringBuilder("/* generated by ScreenShooter: text scale ")
                .append(scale).append(" */\n");
        for (String[] type : TYPE_SCALE) {
            long px = Math.round(Integer.parseInt(type[1]) * scale);
            css.append('.').append(type[0]).append(" { -fx-font-size: ").append(px).append("px; }\n");
        }
        java.nio.file.Path file = java.nio.file.Files.createTempFile("screenshooter-typescale-", ".css");
        java.nio.file.Files.writeString(file, css.toString());
        return file.toUri().toString();
    }

    private void renderNext(Stage stage, List<Capture> captures, int index) {
        if (index >= captures.size()) {
            finish(stage);
            return;
        }
        Capture capture = captures.get(index);
        try {
            AppTheme captureTheme = capture.dark() ? AppTheme.DARK : AppTheme.LIGHT;
            ThemeManager.select(captureTheme);
            ThemeManager.selectPalette(paletteForCapture());
            M3Theme theme = captureTheme.resolve();

            pendingPageReady = null;
            Parent root = buildRoot(capture);
            Scene scene = new Scene(root, capture.width(), heightFor(capture.width()));
            M3Stylesheets.applyTo(scene, theme);
            if (textScale != 1.0) {
                scene.getStylesheets().add(typeScaleStylesheet(textScale));
            }
            if (arabicFace != null) {
                applyArabicFace(root, arabicFace);
            }
            root.setNodeOrientation(com.gym.ui.I18n.nodeOrientation());
            com.gym.ui.I18n.applyFontFamily(root);
            stage.setScene(scene);
            if (watchMutations) {
                installMutationWatch(scene);
            }
            stage.setWidth(capture.width());
            stage.setHeight(heightFor(capture.width()));
            if (screenCapture) {
                stage.setX(0);
                stage.setY(0);
            }
            stage.setOpacity(actionScript.isEmpty() ? 0 : 1);
            if (pendingPageState != null) {
                Runnable state = pendingPageState;
                pendingPageState = null;
                javafx.application.Platform.runLater(() ->
                        javafx.application.Platform.runLater(() -> runWhenWindowed(stage, state, 0)));
            }
            if (pendingGate != null) {
                var gate = pendingGate;
                pendingGate = null;
                gate.showLoginGate();
            }
        } catch (Exception ex) {
            failures.add(capture.shot() + " — build failed: " + ex);
            renderNext(stage, captures, index + 1);
            return;
        }

        long settleMs = SHELL_DASHBOARD_KEY.equals(capture.key()) ? SHELL_SETTLE_MS : screenSettleMs;
        PauseTransition settle = new PauseTransition(Duration.millis(settleMs));
        settle.setOnFinished(e -> snapshotWhenPageReady(stage, capture, captures, index, 0));
        settle.play();
    }

    private void runWhenWindowed(Stage stage, Runnable state, int attempt) {
        boolean hasScene = stage.getScene() != null;
        boolean windowed = hasScene && stage.getScene().getWindow() != null;
        if (windowed || attempt >= 20) {
            state.run();
            return;
        }
        PauseTransition again = new PauseTransition(Duration.millis(50));
        again.setOnFinished(e -> runWhenWindowed(stage, state, attempt + 1));
        again.play();
    }

    private static final int PAGE_READY_RETRIES = 60;
    private static final long PAGE_READY_STEP_MS = 120;

    private void snapshotWhenPageReady(Stage stage, Capture capture, List<Capture> captures,
                                       int index, int attempt) {
        java.util.function.BooleanSupplier ready = pendingPageReady;
        if (ready != null && !ready.getAsBoolean()) {
            if (attempt < PAGE_READY_RETRIES) {
                PauseTransition again = new PauseTransition(Duration.millis(PAGE_READY_STEP_MS));
                again.setOnFinished(e ->
                        snapshotWhenPageReady(stage, capture, captures, index, attempt + 1));
                again.play();
                return;
            }
            failures.add(capture.shot()
                    + " — the page state never finished, so the still does not show it");
        }
        pendingPageReady = null;
        try {
            Parent root = stage.getScene().getRoot();
            root.resize(capture.width(), heightFor(capture.width()));
            root.applyCss();
            if (scrollBottom) {
                scrollToBottom(root);
            }
            if (actionScript.isEmpty()) {
                verifyExpectations(stage);
                if (!expectProps.isEmpty()) {
                    checkProps(stage);
                }
                if (!probeIds.isEmpty()) {
                    runActionScript(stage);
                }
            }
            writeSnapshot(stage, tagShot(
                    renewShot(saleShot(revenueShot(capture, "before")), "before")), "");
            if (lateShotKey != null && lateShotKey.equals(capture.key())) {
                if (!actionScript.isEmpty() || !probeIds.isEmpty()) {
                    runActionScript(stage);
                } else if (pendingLateState != null) {
                    Runnable lateState = pendingLateState;
                    pendingLateState = null;
                    javafx.application.Platform.runLater(lateState);
                }
                PauseTransition late = new PauseTransition(Duration.millis(lateDelayMs));
                Capture lateCapture = renewShot(saleShot(revenueShot(capture, "after")), "after");
                late.setOnFinished(ignored -> whenActionScriptDone(0, () -> {
                    try {
                        if (!Double.isNaN(revenueBeforeSale)
                                && pageController
                                        instanceof com.gym.controller.DashboardController board
                                && board.revenueForCapture() == revenueBeforeSale) {
                            failures.add(lateCapture.shot()
                                    + " — the revenue figure did not change after the sale");
                        }
                        verifyExpectations(stage);
                        writeSnapshot(stage, lateCapture, lateSuffix);
                    } catch (Exception ex) {
                        failures.add(capture.shot() + lateSuffix + " — snapshot failed: " + ex);
                    }
                    renderNext(stage, captures, index + 1);
                }));
                late.play();
                return;
            }
        } catch (Exception ex) {
            failures.add(capture.shot() + " — snapshot failed: " + ex);
        }
        renderNext(stage, captures, index + 1);
    }

    private static void scrollToBottom(Parent root) {
        if (root.lookup("#pageScroll") instanceof javafx.scene.control.ScrollPane pane) {
            pane.setVvalue(1.0);
            pane.applyCss();
            pane.layout();
        }
    }

    private Parent buildIconSheet() {
        java.util.Map<String, String> railLabels = new java.util.LinkedHashMap<>();
        railLabels.put("home", "shell.rail.dashboard");
        railLabels.put("group", "shell.rail.members");
        railLabels.put("sports_gymnastics", "shell.rail.trainers");
        railLabels.put("calendar", "shell.rail.schedule");
        railLabels.put("star", "shell.rail.plans");
        railLabels.put("fitness_center", "shell.rail.equipment");
        railLabels.put("assignment_turned_in", "shell.rail.attendance");
        railLabels.put("credit_card", "shell.rail.finance");
        railLabels.put("person", "shell.rail.staff");
        railLabels.put("settings", "shell.rail.settings");
        javafx.scene.layout.FlowPane grid = new javafx.scene.layout.FlowPane(8, 8);
        grid.setPrefWrapLength(1232);
        for (String name : io.m3fx.controls.icon.M3Icons.names()) {
            io.m3fx.controls.icon.M3Icon glyph = io.m3fx.controls.icon.M3Icon.symbol(name);
            glyph.setSize(32);
            javafx.scene.control.Label nameLabel = new javafx.scene.control.Label(name);
            nameLabel.getStyleClass().add("body-small");
            String key = railLabels.get(name);
            javafx.scene.control.Label useLabel = new javafx.scene.control.Label(
                    key == null ? "" : com.gym.ui.I18n.tr(key));
            useLabel.getStyleClass().add("label-small");
            javafx.scene.layout.VBox tile = new javafx.scene.layout.VBox(6, glyph, nameLabel,
                    useLabel);
            tile.setAlignment(javafx.geometry.Pos.CENTER);
            tile.setPrefWidth(104);
            tile.setStyle("-fx-border-color: #cccccc; -fx-border-radius: 8; -fx-padding: 8;");
            grid.getChildren().add(tile);
        }
        javafx.scene.control.Label title = new javafx.scene.control.Label(
                "Material Symbols catalog - " + io.m3fx.controls.icon.M3Icons.names().size()
                        + " names");
        title.getStyleClass().add("title-large");
        javafx.scene.layout.VBox page = new javafx.scene.layout.VBox(12, title, grid);
        page.setPadding(new javafx.geometry.Insets(24));
        javafx.scene.control.ScrollPane scroll = new javafx.scene.control.ScrollPane(page);
        scroll.setFitToWidth(true);
        return scroll;
    }

    private Parent buildRoot(Capture capture) throws Exception {
        if (LAUNCH_GATE_KEY.equals(capture.key())) {
            AppShellController shell = new AppShellController();
            shell.loadScreen(Screen.DASHBOARD);
            pendingGate = new com.gym.controller.LaunchGateController(shell);
            return shell.getRoot();
        }
        if (ICON_SHEET_KEY.equals(capture.key())) {
            return buildIconSheet();
        }
        if (ANALYTICS_KEY.equals(capture.key())) {
            return com.gym.ui.AnalyticsPage.build();
        }
        if (SHELL_DASHBOARD_KEY.equals(capture.key())
                || (APP_SHELL_KEY.equals(capture.key()) && shellScreen != null)) {
            AppShellController shell = new AppShellController();
            if (signInAsAdmin || signInAsStaff) {
                shell.setSignedInUser(signedInName(), signedInRole());
            }
            shell.loadScreen(Screen.DASHBOARD);
            if (shellScreen != null) {
                Screen target = Screen.byKey(shellScreen);
                if (target == null) {
                    throw new IllegalArgumentException("unknown shell screen: " + shellScreen);
                }
                shell.openScreenViaRail(railKeyFor(target), target, shellSetup(target));
                return shell.getRoot();
            }
            if (paletteShowcase) {
                shell.onOpenCommandPalette();
            }
            return shell.getRoot();
        }
        Screen screen = Screen.byKey(capture.key());
        if (screen == null) {
            throw new IllegalArgumentException("unknown screen key: " + capture.key());
        }
        if (saleBefore != null && !saleBeforeDone) {
            saleBeforeDone = true;
            try {
                com.gym.ui.Data.ensureReady();
                sellOnePlan(com.gym.model.PlanType.valueOf(
                        saleBefore.trim().toUpperCase(java.util.Locale.ROOT)));
            } catch (Exception ex) {
                failures.add(capture.key() + " — the capture sale failed: " + ex);
            }
        }
        System.out.println("[ScreenShooter] session " + capture.key() + " role="
                + com.gym.ui.SessionContext.role() + " name=" + com.gym.ui.SessionContext.name());
        if (signInAsStaff && com.gym.ui.SessionContext.role() != com.gym.model.StaffRole.STAFF) {
            failures.add(capture.key() + " — the harness asked for a STAFF session but the app reads "
                    + com.gym.ui.SessionContext.role());
        }
        if (signInAsManager
                && com.gym.ui.SessionContext.role() != com.gym.model.StaffRole.MANAGER) {
            failures.add(capture.key() + " — the harness asked for a MANAGER session but the app"
                    + " reads " + com.gym.ui.SessionContext.role());
        }
        var controller = screen.create();
        pageController = controller;
        if (trainerId > 0 && controller instanceof com.gym.controller.TrainerProfileController profile) {
            profile.showTrainer(new com.gym.controller.TrainerProfileController.TrainerSnapshot(
                    trainerId, "", "", 0, 0, 0, 0, ""));
            var tabsField = com.gym.controller.TrainerProfileController.class.getDeclaredField("profileTabs");
            tabsField.setAccessible(true);
            ((javafx.scene.control.TabPane) tabsField.get(profile)).getSelectionModel().select(trainerTab);
            if (dossierId > 0) {
                profile.showMedicalProfile(dossierId);
            }
        }

        if (customerStanding != null) {
            resolveStandingMember();
        }
        if (controller instanceof com.gym.controller.MembershipController plans) {
            if (standingSetup != null && standingMembershipId > 0) {
                String[] parts = standingSetup.split(":");
                plans.setStandingForCapture(standingMembershipId,
                        parts[0].trim().toUpperCase(java.util.Locale.ROOT),
                        parts.length > 1 ? Integer.parseInt(parts[1].trim()) : 0);
            }
            if (standingMembershipId > 0) {
                plans.selectAgreementForCapture(standingMembershipId);
            }
        }
        if (customerStanding != null && standingCustomerId > 0
                && controller instanceof com.gym.controller.CustomerProfileController standingMember) {
            standingMember.showMember("", String.format("M-%04d", standingCustomerId));
        }
        if (customerId > 0 && controller instanceof com.gym.controller.CustomerProfileController member) {
            member.showMember("", String.format("M-%04d", customerId));
        }
        if (medicalId > 0 && controller instanceof com.gym.controller.MedicalProfileController medical) {
            try {
                var selected = com.gym.controller.MedicalProfileController.class
                        .getDeclaredField("selectedCustomer");
                selected.setAccessible(true);
                selected.set(medical, new com.gym.dao.CustomerDao().findById(medicalId));
            } catch (ReflectiveOperationException | RuntimeException ex) {
                failures.add("medical-profile — could not preselect member " + medicalId + ": " + ex);
            }
        }
        if (quickCommand != null
                && controller instanceof com.gym.controller.AppShellController shell) {
            pendingPageState = () -> shell.openQuickCommandForCapture(quickCommand);
        }
        if (paymentLookup != null
                && controller instanceof com.gym.controller.PaymentController payment) {
            pendingPageState = () -> payment.showLookupSuggestionsForCapture(
                    lookupQuery(paymentLookup));
        }
        if (paymentMoved
                && controller instanceof com.gym.controller.PaymentController payment) {
            pendingPageState = () -> {
                payment.showLookupSuggestionsForCapture(lookupQuery("number"));
                payment.moveLookupHighlightForCapture(1);
            };
        }
        if (paymentPick != null
                && controller instanceof com.gym.controller.PaymentController payment) {
            pendingPageState = () -> payment.pickSuggestionForCapture(pickQuery(paymentPick));
            pendingPageReady = payment::lookupReadyForCapture;
        }
        if (attendanceLookup != null
                && controller instanceof com.gym.controller.AttendanceController gateway) {
            pendingPageState = () -> gateway.showLookupSuggestionsForCapture(
                    lookupQuery(attendanceLookup));
        }
        if (equipmentStatus != null
                && controller instanceof com.gym.controller.EquipmentController equipment) {
            int assetId = parseAssetId(equipmentStatus);
            pendingPageState = () -> equipment.applyStatusForCapture(assetId);
            pendingPageReady = equipment::ledgerShowsCaptureChange;
        }
        if (sellPicker
                && controller instanceof com.gym.controller.MembershipController plans) {
            pendingPageState = sellPickerSelected
                    ? plans::openSellPickerWithFirstMemberSelectedForCapture
                    : plans::openSellPickerForCapture;
        }
        if (bookSlots && controller instanceof com.gym.controller.ScheduleController plan) {
            pendingPageState = () -> plan.openSlotPickerForCapture(bookSlotsQuery);
        }
        if (bookMember && controller instanceof com.gym.controller.ScheduleController plan) {
            pendingPageState = () -> plan.openMemberStepForCapture(bookMemberQuery);
        }
        if (renewMembership
                && controller instanceof com.gym.controller.MembershipController plans) {
            lateSuffix = "";
            lateShotKey = "membership";
            lateDelayMs = Math.max(lateDelayMs, 2000);
            pendingLateState = () -> {
                int id = futureMembershipId();
                if (id > 0) {
                    plans.renewForCapture(id);
                } else {
                    failures.add("membership — no live agreement to renew");
                }
            };
        }
        if (sellPlan != null
                && controller instanceof com.gym.controller.DashboardController board) {
            com.gym.model.PlanType plan = null;
            try {
                plan = com.gym.model.PlanType.valueOf(
                        sellPlan.trim().toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException unknown) {
                failures.add("dashboard — --sell-plan=" + sellPlan + " is not a plan type");
            }
            if (plan != null) {
                com.gym.model.PlanType chosen = plan;
                lateSuffix = "";
                lateShotKey = "dashboard";
                lateDelayMs = Math.max(lateDelayMs, 2500);
                pendingLateState = () -> {
                    revenueBeforeSale = board.revenueForCapture();
                    try {
                        board.sellPlanForCapture(chosen);
                    } catch (Exception ex) {
                        failures.add("dashboard — the capture sale failed: " + ex);
                    }
                    board.refreshData();
                };
            }
        }
        if (scheduleFilter != null
                && controller instanceof com.gym.controller.ScheduleController agenda) {
            try {
                com.gym.model.SessionStatus only = com.gym.model.SessionStatus.valueOf(
                        scheduleFilter.trim().toUpperCase(java.util.Locale.ROOT));
                pendingPageState = () -> agenda.showOnlyStatusForCapture(only);
                pendingPageReady = agenda::agendaReadyForCapture;
            } catch (IllegalArgumentException unknown) {
                failures.add("schedule — --schedule-filter=" + scheduleFilter
                        + " is not a session status");
            }
        }
        if (scheduleRange != null
                && controller instanceof com.gym.controller.ScheduleController agenda) {
            java.time.LocalDate[] window = parseRangeWindow(scheduleRange);
            if (window == null) {
                failures.add("schedule — --schedule-range=" + scheduleRange
                        + " is not from:to as yyyy-MM-dd dates or day offsets");
            } else {
                pendingPageState = () -> agenda.applyRangeForCapture(window[0], window[1]);
                pendingPageReady = agenda::agendaReadyForCapture;
            }
        }
        if (revealPassword && controller instanceof com.gym.controller.LoginController login) {
            pendingPageState = () -> login.revealPasswordForCapture(CAPTURE_PASSWORD);
        }
        if (memberDialog && controller instanceof com.gym.controller.CustomerListController roster) {
            pendingPageState = () -> {
                try {
                    roster.onAdd();
                } catch (RuntimeException ex) {
                    failures.add("customer-list — could not open the add-member dialog: " + ex);
                }
            };
        }
        if (paletteShowcase
                && controller instanceof com.gym.controller.AppShellController shell) {
            shell.onOpenCommandPalette();
        }
        if (membershipSheet && controller instanceof com.gym.controller.MembershipController membership) {
            openMembershipSheetWhenLoaded(membership);
        }
        return controller.getRoot();
    }

    private ThemePalette paletteForCapture() {
        if (palette == null) {
            return ThemeManager.palette();
        }
        String value = palette.trim();
        if (value.toLowerCase(java.util.Locale.ROOT).startsWith("custom:")) {
            try {
                return ThemePalette.custom(javafx.scene.paint.Color.web(
                        value.substring("custom:".length()).trim()));
            } catch (IllegalArgumentException notAColour) {
                failures.add("--palette=" + palette + " is not a colour; using the default palette");
                return ThemePalette.DEFAULT;
            }
        }
        return ThemePalette.byId(value).orElseGet(() -> {
            failures.add("--palette=" + palette + " is not a quick theme; using the default palette");
            return ThemePalette.DEFAULT;
        });
    }

    private static int parseAssetId(String raw) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    private void openMembershipSheetWhenLoaded(com.gym.controller.MembershipController membership) {
        new javafx.animation.AnimationTimer() {
            @Override
            public void handle(long now) {
                try {
                    var idsField = com.gym.controller.MembershipController.class
                            .getDeclaredField("rowMembershipIds");
                    idsField.setAccessible(true);
                    var ids = (java.util.Map<String, Integer>) idsField.get(membership);
                    if (ids.isEmpty()) {
                        return;
                    }
                    stop();
                    var selectedField = com.gym.controller.MembershipController.class
                            .getDeclaredField("selectedMembershipId");
                    selectedField.setAccessible(true);
                    selectedField.set(membership, ids.values().iterator().next());
                    var apply = com.gym.controller.MembershipController.class
                            .getDeclaredMethod("applyDetailSheet");
                    apply.setAccessible(true);
                    apply.invoke(membership);
                    var sheetField = com.gym.controller.MembershipController.class
                            .getDeclaredField("membershipDetailSheet");
                    sheetField.setAccessible(true);
                    ((javafx.scene.Node) sheetField.get(membership)).setVisible(true);
                } catch (ReflectiveOperationException | RuntimeException ex) {
                    stop();
                    failures.add("membership — could not open the inspector sheet: " + ex);
                }
            }
        }.start();
    }

    private Capture tagShot(Capture capture) {
        if (shotTag == null) {
            return capture;
        }
        String screen = screenFilter.size() > 1 ? "_" + capture.key() : "";
        return new Capture(shotTag + screen + "_" + (capture.dark() ? "dark" : "light")
                + "_w" + capture.width(), capture.key(), capture.dark(), capture.width());
    }

    private void applyArabicFace(Parent root, String face) {
        String family;
        switch (face.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "cairo" -> family = M3Fonts.ARABIC_FAMILY;
            case "noto" -> {
                family = "Noto Sans Arabic";
                loadCompareFonts("NotoSansArabic-Regular.ttf", "NotoSansArabic-Medium.ttf",
                        "NotoSansArabic-Bold.ttf");
            }
            case "plex" -> {
                family = "IBM Plex Sans Arabic";
                loadCompareFonts("IBMPlexSansArabic-Regular.ttf", "IBMPlexSansArabic-Medium.ttf",
                        "IBMPlexSansArabic-Bold.ttf");
            }
            default -> {
                failures.add("arabic face — --arabic-face=" + face + " is not a candidate");
                return;
            }
        }
        if (M3Fonts.ARABIC_FAMILY.equals(family)) {
            return;
        }
        try {
            StringBuilder css = new StringBuilder();
            for (String path : new String[] {"/io/m3fx/css/m3fx.css", "/theme/app.css"}) {
                try (var in = getClass().getResourceAsStream(path)) {
                    if (in != null) {
                        css.append(new String(in.readAllBytes(),
                                java.nio.charset.StandardCharsets.UTF_8)).append('\n');
                    }
                }
            }
            String text = css.toString()
                    .replace(M3Fonts.ARABIC_MEDIUM, family + " Medium")
                    .replace(M3Fonts.ARABIC_BOLD, family + " Bold")
                    .replace(M3Fonts.ARABIC_REGULAR, family);
            java.nio.file.Path file = java.nio.file.Files.createTempFile("arabic-face", ".css");
            java.nio.file.Files.writeString(file, text);
            root.getStylesheets().add(file.toUri().toString());
        } catch (Exception ex) {
            failures.add("arabic face — could not build the override stylesheet: " + ex);
        }
    }

    private void loadCompareFonts(String... files) {
        for (String file : files) {
            try (var in = getClass().getResourceAsStream("/fonts/compare/" + file)) {
                if (in != null) {
                    javafx.scene.text.Font.loadFont(in, 12);
                } else {
                    failures.add("arabic face — /fonts/compare/" + file + " is missing");
                }
            } catch (Exception ex) {
                failures.add("arabic face — could not load " + file + ": " + ex);
            }
        }
    }

    private Capture renewShot(Capture capture, String when) {
        if (!renewMembership || !"membership".equals(capture.key())) {
            return capture;
        }
        return new Capture("renew_" + when + "_"
                + (capture.dark() ? "dark" : "light") + "_w" + capture.width(),
                capture.key(), capture.dark(), capture.width());
    }

    private int futureMembershipId() {
        try {
            java.time.LocalDate today = java.time.LocalDate.now();
            for (com.gym.model.Membership membership
                    : new com.gym.dao.MembershipDao().findAll()) {
                String end = membership.getEndDate();
                if (end != null && !end.isBlank()
                        && java.time.LocalDate.parse(end).isAfter(today)
                        && membership.getStatus() != com.gym.model.MembershipStatus.CANCELLED) {
                    return membership.getId();
                }
            }
        } catch (Exception ex) {
            failures.add("membership — could not read the agreements: " + ex);
        }
        return 0;
    }

    private Capture saleShot(Capture capture) {
        if (saleBefore == null || !"payment".equals(capture.key())) {
            return capture;
        }
        return new Capture("finance_after_sale_"
                + (capture.dark() ? "dark" : "light") + "_w" + capture.width(),
                capture.key(), capture.dark(), capture.width());
    }

    private void sellOnePlan(com.gym.model.PlanType plan) throws Exception {
        for (com.gym.model.Customer customer : new com.gym.dao.CustomerDao().findAll()) {
            if (customer.getStatus() == com.gym.model.CustomerStatus.ACTIVE) {
                com.gym.data.MembershipSales.sell(customer.getId(), plan);
                return;
            }
        }
        throw new IllegalStateException("no ACTIVE customer to sell a plan to");
    }

    private Capture revenueShot(Capture capture, String when) {
        if (sellPlan == null || !"dashboard".equals(capture.key())) {
            return capture;
        }
        return new Capture("dashboard_revenue_" + when + "_"
                + (capture.dark() ? "dark" : "light") + "_w" + capture.width(),
                capture.key(), capture.dark(), capture.width());
    }

    private static String railKeyFor(Screen screen) {
        return switch (screen) {
            case TRAINER_PROFILE, TRAINER_LIST -> "navTrainers";
            case CUSTOMER_PROFILE, CUSTOMER_LIST -> "navCustomers";
            case STAFF -> "navStaff";
            case SETTINGS -> "navSettings";
            case PAYMENT -> "navPayments";
            default -> throw new IllegalArgumentException(
                    "--shell-screen has no rail destination for " + screen.key());
        };
    }

    private java.util.function.Consumer<Object> shellSetup(Screen target) {
        if (target == Screen.TRAINER_PROFILE && trainerId > 0) {
            return controller -> {
                if (controller instanceof com.gym.controller.TrainerProfileController profile) {
                    profile.showTrainer(new com.gym.controller.TrainerProfileController.TrainerSnapshot(
                            trainerId, "", "", 0, 0, 0, 0, ""));
                }
            };
        }
        return null;
    }

    private static String selector(String raw) {
        return raw.trim().replaceFirst("^#", "");
    }

    private void whenActionScriptDone(long waitedMs, Runnable next) {
        Thread worker = actionWorker;
        if (worker == null) {
            next.run();
            return;
        }
        if (worker.isAlive()) {
            if (waitedMs >= ACTION_JOIN_MS) {
                failures.add("the action script did not finish within " + (ACTION_JOIN_MS / 1000)
                        + "s, so the late still was written before it ended");
                System.out.println("[ScreenShooter] act script still running after "
                        + (ACTION_JOIN_MS / 1000) + "s");
                actionWorker = null;
                next.run();
                return;
            }
            PauseTransition again = new PauseTransition(Duration.millis(200));
            again.setOnFinished(e -> whenActionScriptDone(waitedMs + 200, next));
            again.play();
            return;
        }
        System.out.println("[ScreenShooter] act script finished after "
                + waitedMs + "ms of extra wait");
        actionWorker = null;
        PauseTransition redraw = new PauseTransition(Duration.millis(400));
        redraw.setOnFinished(e -> next.run());
        redraw.play();
    }

    private void runActionScript(Stage stage) {
        Thread worker = new Thread(() -> {
          try {
            javafx.scene.robot.Robot robot = null;
            if (!actionScript.isEmpty()) {
                try {
                    robot = robotOnFx();
                } catch (Exception ex) {
                    failures.add("act script — no robot on this display: " + ex);
                    return;
                }
            }
            javafx.application.Platform.runLater(() -> {
                stage.toFront();
                stage.requestFocus();
            });
            try {
                Thread.sleep(300);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            }
            for (String selector : expectBefore) {
                String wanted = selector.trim();
                if (!wanted.isEmpty() && !showsNow(stage, wanted)) {
                    failures.add("the page does not show " + wanted
                            + " before the run, so the interaction had no target");
                }
            }
            probeNodes(stage, "before");
            guardPropsBeforeAct(stage);
            for (String raw : actionScript) {
                String step = raw.trim();
                if (step.isEmpty()) {
                    continue;
                }
                try {
                    if (robot == null) {
                        failures.add("act script — a gesture step needs a robot and this run has none");
                        continue;
                    }
                    if (step.startsWith("wait:")) {
                        Thread.sleep(Long.parseLong(step.substring("wait:".length()).trim()));
                    } else if (step.startsWith("click:")) {
                        clickForRobot(stage, robot, selector(step.substring("click:".length())), false);
                        Thread.sleep(400);
                    } else if (step.startsWith("press:")) {
                        clickForRobot(stage, robot, selector(step.substring("press:".length())), true);
                        Thread.sleep(400);
                    } else if (step.startsWith("type:")) {
                        typeForRobot(stage, robot, selector(step.substring("type:".length())));
                        Thread.sleep(400);
                    } else if (step.startsWith("key:")) {
                        pressKey(robot, step.substring("key:".length()).trim());
                        Thread.sleep(400);
                    } else if (step.startsWith("hover:")) {
                        hoverForRobot(stage, robot, selector(step.substring("hover:".length())));
                        Thread.sleep(1200);
                    } else if (step.startsWith("select:")) {
                        selectRow(stage, step.substring("select:".length()));
                        Thread.sleep(400);
                    } else {
                        failures.add("act script — unknown step: " + step);
                    }
                } catch (Exception ex) {
                    failures.add("act script — " + step + ": " + ex);
                }
            }
            probeNodes(stage, "after");
            checkProps(stage);
          } catch (Throwable t) {
            failures.add("act script — the worker thread died: " + t);
            System.out.println("[ScreenShooter] act script worker died: " + t);
            t.printStackTrace(System.out);
          }
        }, "screenshooter-actions");
        worker.setDaemon(true);
        actionWorker = worker;
        worker.start();
    }

    private void selectRow(Stage stage, String spec) {
        String raw = spec.trim();
        int eq = raw.indexOf('=');
        if (eq <= 0) {
            failures.add("act select — expected #table=value or #table=#N, got: " + raw);
            return;
        }
        String id = selector(raw.substring(0, eq));
        String want = raw.substring(eq + 1).trim();
        java.util.concurrent.FutureTask<String> task = new java.util.concurrent.FutureTask<>(() -> {
            javafx.scene.Node node = nodeById(stage, id);
            if (!(node instanceof javafx.scene.control.TableView<?> table)) {
                return "#" + id + " is not a table";
            }
            if (table.getColumns().isEmpty()) {
                return "#" + id + " has no columns to read";
            }
            int chosen = -1;
            if (want.startsWith("#")) {
                try {
                    chosen = Integer.parseInt(want.substring(1).trim()) - 1;
                } catch (NumberFormatException nfe) {
                    return "row position is not a number: " + want;
                }
                if (chosen < 0 || chosen >= table.getItems().size()) {
                    return "row " + want + " is outside " + table.getItems().size() + " rows";
                }
            } else {
                int matches = 0;
                for (int i = 0; i < table.getItems().size(); i++) {
                    Object value = table.getColumns().get(0).getCellData(i);
                    String text = value == null ? "" : String.valueOf(value).trim();
                    if (text.equalsIgnoreCase(want)) {
                        matches++;
                        chosen = i;
                    }
                }
                if (matches == 0) {
                    return "no row starts with \"" + want + "\"";
                }
                if (matches > 1) {
                    return matches + " rows start with \"" + want + "\", so name one with #N";
                }
            }
            table.getSelectionModel().clearAndSelect(chosen);
            table.scrollTo(chosen);
            Object first = table.getColumns().get(0).getCellData(chosen);
            return "row " + (chosen + 1) + " of " + table.getItems().size() + " selected, first cell \""
                    + (first == null ? "" : String.valueOf(first).trim()) + "\"";
        });
        javafx.application.Platform.runLater(task);
        try {
            String answer = task.get(5, java.util.concurrent.TimeUnit.SECONDS);
            if (answer != null && (answer.startsWith("no row") || answer.startsWith("row #")
                    || answer.contains("is not a table") || answer.contains("no columns")
                    || answer.contains("outside") || answer.contains("rows start")
                    || answer.contains("not a number"))) {
                failures.add("act select #" + id + " — " + answer);
                System.out.println("[ScreenShooter] act select #" + id + " -> " + answer);
            } else {
                System.out.println("[ScreenShooter] act select #" + id + " -> " + answer);
            }
        } catch (Exception ex) {
            failures.add("act select #" + id + " — " + ex);
        }
    }

    private boolean scrollIntoView(Stage stage, javafx.scene.Node control) {
        javafx.scene.Node scroller = control.getParent();
        javafx.scene.control.ScrollPane pane = null;
        while (scroller != null) {
            if (scroller instanceof javafx.scene.control.ScrollPane found) {
                pane = found;
                break;
            }
            scroller = scroller.getParent();
        }
        if (pane == null || pane.getContent() == null || stage.getScene() == null) {
            return false;
        }
        javafx.geometry.Bounds viewport = pane.getViewportBounds();
        javafx.geometry.Bounds content = pane.getContent().getLayoutBounds();
        javafx.geometry.Bounds target = control.localToScene(control.getBoundsInLocal());
        javafx.geometry.Bounds paneInScene = pane.localToScene(pane.getBoundsInLocal());
        if (viewport == null || viewport.getHeight() <= 0 || content.getHeight() <= 0) {
            return false;
        }
        double offset = target.getMinY() - paneInScene.getMinY() + pane.getVvalue()
                * (content.getHeight() - viewport.getHeight());
        double want = (offset - viewport.getHeight() / 2 + target.getHeight() / 2)
                / (content.getHeight() - viewport.getHeight());
        want = Math.max(0, Math.min(1, want));
        if (Math.abs(want - pane.getVvalue()) < 0.01) {
            return false;
        }
        double was = pane.getVvalue();
        pane.setVvalue(want);
        System.out.println("[ScreenShooter] scrolled #" + control.getId() + " into view: vvalue "
                + Math.round(pane.getVvalue() * 100) / 100.0 + " (was "
                + Math.round(was * 100) / 100.0 + ")");
        return true;
    }

    private void hoverForRobot(Stage stage, javafx.scene.robot.Robot robot, String fxId)
            throws Exception {
        javafx.scene.Node control = awaitNode(stage, fxId, ACT_NODE_WAIT_MS);
        if (control == null) {
            throw new IllegalArgumentException("no node with fx:id " + fxId + " after waiting "
                    + (ACT_NODE_WAIT_MS / 1000) + "s");
        }
        for (int attempt = 1; attempt <= 3; attempt++) {
            final int attemptNumber = attempt;
            java.util.concurrent.FutureTask<String> gesture =
                    new java.util.concurrent.FutureTask<>(() -> {
                        javafx.geometry.Bounds box =
                                control.localToScreen(control.getLayoutBounds());
                        if (box == null || box.getWidth() <= 0 || box.getHeight() <= 0) {
                            return "the control has no on-screen box to hover";
                        }
                        double x = box.getMinX() + Math.min(6, box.getWidth() / 4);
                        double y = box.getMinY() + box.getHeight() / 2;
                        robot.mouseMove(x, y);
                        System.out.println("[ScreenShooter] act hover #" + fxId + " attempt "
                                + attemptNumber + " at " + Math.round(x) + "," + Math.round(y)
                                + " box " + Math.round(box.getMinX()) + ".."
                                + Math.round(box.getMaxX()) + " x " + Math.round(box.getMinY())
                                + ".." + Math.round(box.getMaxY()) + " pointer "
                                + robot.getMouseX() + "," + robot.getMouseY()
                                + " disabled=" + control.isDisabled());
                        return null;
                    });
            javafx.application.Platform.runLater(gesture);
            String problem = gesture.get(5, java.util.concurrent.TimeUnit.SECONDS);
            if (problem != null) {
                throw new IllegalStateException(fxId + ": " + problem);
            }
            Thread.sleep(600);
            java.util.concurrent.FutureTask<Boolean> inside = new java.util.concurrent.FutureTask<>(() -> {
                javafx.geometry.Bounds box = control.localToScreen(control.getLayoutBounds());
                return box != null && box.contains(robot.getMouseX(), robot.getMouseY());
            });
            javafx.application.Platform.runLater(inside);
            if (inside.get(5, java.util.concurrent.TimeUnit.SECONDS)) {
                break;
            }
            System.out.println("[ScreenShooter] act hover #" + fxId
                    + " — the pointer is not inside the control yet, retrying");
        }
        Thread.sleep(900);
        javafx.application.Platform.runLater(this::reportTooltipPopups);
    }

    private void reportTooltipPopups() {
        int popups = 0;
        for (javafx.stage.Window window : javafx.stage.Window.getWindows()) {
            if (window instanceof javafx.scene.control.Tooltip tooltip && window.isShowing()) {
                popups++;
                System.out.println("[ScreenShooter] tooltip popup showing: \""
                        + tooltip.getText() + "\"");
            }
        }
        System.out.println("[ScreenShooter] tooltip popups on screen: " + popups);
    }

    private javafx.scene.robot.Robot robotOnFx() throws Exception {
        java.util.concurrent.FutureTask<javafx.scene.robot.Robot> task =
                new java.util.concurrent.FutureTask<>(javafx.scene.robot.Robot::new);
        javafx.application.Platform.runLater(task);
        return task.get(5, java.util.concurrent.TimeUnit.SECONDS);
    }

    private void clickForRobot(Stage stage, javafx.scene.robot.Robot robot, String fxId,
                               boolean inProcess) throws Exception {
        javafx.scene.Node control = awaitNode(stage, fxId, ACT_NODE_WAIT_MS);
        if (control == null) {
            throw new IllegalArgumentException("no node with fx:id " + fxId + " after waiting "
                    + (ACT_NODE_WAIT_MS / 1000) + "s");
        }
        java.util.concurrent.FutureTask<Boolean> scrolled = new java.util.concurrent.FutureTask<>(
                () -> scrollIntoView(stage, control));
        javafx.application.Platform.runLater(scrolled);
        if (scrolled.get(5, java.util.concurrent.TimeUnit.SECONDS)) {
            Thread.sleep(500);
        }
        java.util.concurrent.FutureTask<String> gesture = new java.util.concurrent.FutureTask<>(() -> {
            javafx.scene.Node target = clickTarget(control);
            javafx.geometry.Bounds box = target.localToScreen(target.getLayoutBounds());
            if (box == null || box.getWidth() <= 0 || box.getHeight() <= 0) {
                return "the control has no on-screen box to click";
            }
            double x = box.getMinX() + box.getWidth() / 2;
            double y = box.getMinY() + box.getHeight() / 2;
            javafx.geometry.Rectangle2D window = new javafx.geometry.Rectangle2D(
                    stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight());
            if (!window.contains(x, y)) {
                return "the control's centre " + Math.round(x) + "," + Math.round(y)
                        + " is outside the window " + Math.round(window.getWidth()) + "x"
                        + Math.round(window.getHeight()) + " at " + Math.round(window.getMinX())
                        + "," + Math.round(window.getMinY());
            }
            if (inProcess) {
                dispatchClick(target, x, y);
            } else {
                robot.mouseMove(x, y);
                robot.mousePress(javafx.scene.input.MouseButton.PRIMARY);
                robot.mouseRelease(javafx.scene.input.MouseButton.PRIMARY);
            }
            javafx.scene.Node focusOwner = target.getScene() == null ? null
                    : target.getScene().getFocusOwner();
            System.out.println("[ScreenShooter] act " + (inProcess ? "press" : "click") + " #"
                    + fxId + " at " + Math.round(x) + "," + Math.round(y) + " pointer "
                    + robot.getMouseX() + "," + robot.getMouseY() + " on "
                    + target.getClass().getSimpleName()
                    + " windowFocused=" + stage.isFocused()
                    + " focusOwner=" + (focusOwner == null ? "none"
                            : focusOwner.getClass().getSimpleName()
                                    + "#" + focusOwner.getId()));
            return null;
        });
        boolean wasDisabled = "true".equals(readProp(stage, fxId, "disabled"));
        javafx.application.Platform.runLater(gesture);
        String problem = gesture.get(5, java.util.concurrent.TimeUnit.SECONDS);
        if (problem != null) {
            throw new IllegalStateException(fxId + ": " + problem);
        }
        Thread.sleep(350);
        javafx.scene.Node focusAfter = focusAfterId.isEmpty() ? null
                : awaitNode(stage, focusAfterId, ACT_NODE_WAIT_MS);
        if (focusAfter != null) {
            java.util.concurrent.FutureTask<Boolean> held =
                    new java.util.concurrent.FutureTask<>(() -> holdsFocus(focusAfter));
            javafx.application.Platform.runLater(held);
            System.out.println("[ScreenShooter] act focusAfter #" + focusAfterId
                    .replaceFirst("^#", "") + " held=" + held.get(5,
                            java.util.concurrent.TimeUnit.SECONDS));
        } else if (!focusAfterId.isEmpty()) {
            System.out.println("[ScreenShooter] act focusAfter #" + focusAfterId
                    + " not found, so it cannot count as where the focus went");
        }
        java.util.concurrent.FutureTask<String> verdict = new java.util.concurrent.FutureTask<>(
                () -> clickVerdict(control, wasDisabled, focusAfter));
        javafx.application.Platform.runLater(verdict);
        String why = verdict.get(5, java.util.concurrent.TimeUnit.SECONDS);
        System.out.println("[ScreenShooter] act " + (inProcess ? "press" : "click") + " #" + fxId
                + (why.isEmpty() ? " reached the control" : " -> " + why));
        if (!why.isEmpty()) {
            failures.add("act " + (inProcess ? "press" : "click") + " #" + fxId + " — " + why);
        }
    }

    private static String clickVerdict(javafx.scene.Node control, boolean wasDisabled,
                                       javafx.scene.Node focusAfter) {
        if (control.getScene() == null || !control.isVisible()) {
            return "";
        }
        if (!wasDisabled && control.isDisabled()) {
            return "";
        }
        if (control.isHover() || holdsFocus(control)) {
            return "";
        }
        if (focusAfter != null && holdsFocus(focusAfter)) {
            return "";
        }
        return "the pointer is not over it and nothing took focus, so the click did not land";
    }

    private void probeNodes(Stage stage, String phase) {
        for (String raw : probeIds) {
            String id = raw.trim().replaceFirst("^#", "");
            if (id.isEmpty()) {
                continue;
            }
            java.util.concurrent.FutureTask<String> task =
                    new java.util.concurrent.FutureTask<>(() -> describeNode(stage, id));
            javafx.application.Platform.runLater(task);
            try {
                System.out.println("[ScreenShooter] probe " + phase + " " + task.get(
                        5, java.util.concurrent.TimeUnit.SECONDS));
            } catch (Exception ex) {
                System.out.println("[ScreenShooter] probe " + phase + " #" + id
                        + " could not be read: " + ex);
            }
        }
    }

    private void guardPropsBeforeAct(Stage stage) {
        for (String raw : expectProps) {
            String spec = raw.trim();
            int eq = spec.lastIndexOf('=');
            if (spec.isEmpty() || eq <= 0) {
                continue;
            }
            String path = spec.substring(0, eq).trim();
            String want = spec.substring(eq + 1).trim();
            int dot = path.lastIndexOf('.');
            if (dot <= 0) {
                continue;
            }
            String id = selector(path.substring(0, dot));
            String prop = path.substring(dot + 1).trim();
            String before = readProp(stage, id, prop);
            System.out.println("[ScreenShooter] before #" + id + "." + prop + " reads \"" + before
                    + "\", expected to change to \"" + want + "\"");
            if (want.equals(before)) {
                failures.add("#" + id + "." + prop + " already read \"" + before
                        + "\" before the action, so the still cannot show that anything changed");
            }
        }
    }

    private void checkProps(Stage stage) {
        for (String raw : expectProps) {
            String spec = raw.trim();
            int eq = spec.lastIndexOf('=');
            if (spec.isEmpty() || eq <= 0) {
                continue;
            }
            String path = spec.substring(0, eq).trim();
            String want = spec.substring(eq + 1).trim();
            int dot = path.lastIndexOf('.');
            if (dot <= 0) {
                failures.add("expect-prop — no property in " + spec);
                continue;
            }
            String id = selector(path.substring(0, dot));
            String prop = path.substring(dot + 1).trim();
            long started = System.currentTimeMillis();
            String got = readProp(stage, id, prop);
            if (!javafx.application.Platform.isFxApplicationThread()) {
                long deadline = started + propWaitMs;
                while (!want.equals(got) && System.currentTimeMillis() < deadline) {
                    try {
                        Thread.sleep(300);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                    got = readProp(stage, id, prop);
                }
            }
            long took = System.currentTimeMillis() - started;
            String verdict = want.equals(got)
                    ? "matched after " + took + "ms"
                    : "still unmatched after " + took + "ms of polling";
            System.out.println("[ScreenShooter] check #" + id + "." + prop + " reads \"" + got
                    + "\", expected \"" + want + "\" — " + verdict);
            if (!want.equals(got)) {
                failures.add("#" + id + "." + prop + " reads \"" + got + "\" but should read \""
                        + want + "\" (" + verdict + ")");
            }
        }
    }

    private static String readProp(Stage stage, String id, String prop) {
        if (javafx.application.Platform.isFxApplicationThread()) {
            return propOf(stage, id, prop);
        }
        java.util.concurrent.FutureTask<String> task =
                new java.util.concurrent.FutureTask<>(() -> propOf(stage, id, prop));
        javafx.application.Platform.runLater(task);
        try {
            return task.get(5, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception ex) {
            return "unreadable: " + ex;
        }
    }

    private static String propOf(Stage stage, String id, String prop) {
            javafx.scene.Node node = nodeById(stage, id);
            if (node == null) {
                return "MISSING";
            }
            return switch (prop) {
                case "visible" -> String.valueOf(node.isVisible());
                case "disabled" -> String.valueOf(node.isDisabled());
                case "selected" -> node instanceof javafx.scene.control.Toggle toggle
                        ? String.valueOf(toggle.isSelected()) : "not-a-toggle";
                case "text" -> node instanceof javafx.scene.control.TextInputControl input
                        ? input.getText() : "no-text";
                case "activeIndex", "canNext", "canPrev", "items" -> carouselProp(node, prop);
                case "rows" -> node instanceof javafx.scene.control.TableView<?> table
                        ? String.valueOf(table.getItems().size()) : "no-rows";
                default -> "unknown-property";
            };
    }

    private static String carouselProp(javafx.scene.Node node, String prop) {
        if (!(node instanceof io.m3fx.controls.carousel.M3Carousel carousel)) {
            return "not-a-carousel";
        }
        return switch (prop) {
            case "activeIndex" -> String.valueOf(carousel.getActiveIndex());
            case "items" -> String.valueOf(carousel.getItems().size());
            case "canNext" -> String.valueOf(carousel.canScrollNextProperty().get());
            case "canPrev" -> String.valueOf(carousel.canScrollPrevProperty().get());
            default -> "unknown-property";
        };
    }

    private static String describeNode(Stage stage, String id) {
        javafx.scene.Node node = nodeById(stage, id);
        if (node == null) {
            return "#" + id + " MISSING from the scene";
        }
        StringBuilder sb = new StringBuilder("#" + id).append(' ').append(node.getClass().getName());
        sb.append(" visible=").append(node.isVisible())
                .append(" disabled=").append(node.isDisabled())
                .append(" focused=").append(node.isFocusWithin())
                .append(" width=").append(Math.round(node.getLayoutBounds().getWidth()))
                .append(" height=").append(Math.round(node.getLayoutBounds().getHeight()))
                .append(" minX=").append(Math.round(node.getLayoutBounds().getMinX()))
                .append(" orientation=").append(node.getEffectiveNodeOrientation());
        if (node instanceof javafx.scene.control.TextInputControl input) {
            sb.append(" text=\"").append(input.getText()).append('"')
                    .append(" editable=").append(input.isEditable());
        }
        if (node instanceof io.m3fx.controls.textfield.M3TextField field) {
            sb.append(" inner=").append(field.getInput().getClass().getSimpleName())
                    .append(" innerText=\"").append(field.getInput().getText()).append('"')
                    .append(" innerEditable=").append(field.getInput().isEditable())
                    .append(" innerFocused=").append(field.getInput().isFocusWithin());
        }
        if (node instanceof javafx.scene.control.ToggleButton toggle) {
            sb.append(" selected=").append(toggle.isSelected())
                    .append(" onAction=").append(toggle.getOnAction() != null)
                    .append(" userData=").append(toggle.getUserData());
        }
        if (node instanceof io.m3fx.controls.carousel.M3Carousel carousel) {
            sb.append(" activeIndex=").append(carousel.getActiveIndex())
                    .append(" items=").append(carousel.getItems().size())
                    .append(" canNext=").append(carousel.canScrollNextProperty().get())
                    .append(" canPrev=").append(carousel.canScrollPrevProperty().get());
        }
        if (node instanceof javafx.scene.control.TableView<?> table) {
            sb.append(" rows=").append(table.getItems().size());
        }
        return sb.toString();
    }

    private static javafx.scene.Node awaitNode(Stage stage, String rawId, long timeoutMs) {
        String fxId = rawId.trim().replaceFirst("^#", "");
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            java.util.concurrent.FutureTask<javafx.scene.Node> task =
                    new java.util.concurrent.FutureTask<>(() -> nodeById(stage, fxId));
            javafx.application.Platform.runLater(task);
            try {
                javafx.scene.Node found = task.get(5, java.util.concurrent.TimeUnit.SECONDS);
                if (found != null) {
                    return found;
                }
            } catch (Exception ex) {
            }
            try {
                Thread.sleep(100);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return null;
            }
        }
        return null;
    }

    private static javafx.scene.Node nodeById(Stage stage, String fxId) {
        if (stage.getScene() == null) {
            return null;
        }
        javafx.scene.Node found = stage.getScene().lookup("#" + fxId);
        return found != null ? found : findById(stage.getScene().getRoot(), fxId);
    }

    private static javafx.scene.Node findById(javafx.scene.Node node, String fxId) {
        if (fxId.equals(node.getId())) {
            return node;
        }
        if (node instanceof javafx.scene.Parent parent) {
            for (javafx.scene.Node child : parent.getChildrenUnmodifiable()) {
                javafx.scene.Node found = findById(child, fxId);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static javafx.scene.Node clickTarget(javafx.scene.Node node) {
        if (node instanceof io.m3fx.controls.textfield.M3TextField field) {
            return field.getInput();
        }
        return node;
    }

    private static boolean holdsFocus(javafx.scene.Node node) {
        if (node == null || node.getScene() == null) {
            return false;
        }
        javafx.scene.Node owner = node.getScene().getFocusOwner();
        while (owner != null) {
            if (owner == node) {
                return true;
            }
            owner = owner.getParent();
        }
        return false;
    }

    private static void dispatchClick(javafx.scene.Node node, double screenX, double screenY) {
        javafx.geometry.Point2D local = node.screenToLocal(screenX, screenY);
        javafx.geometry.Point2D scenePoint = node.localToScene(local);
        javafx.scene.input.PickResult pick =
                new javafx.scene.input.PickResult(node, scenePoint.getX(), scenePoint.getY());
        javafx.event.Event.fireEvent(node, mouse(javafx.scene.input.MouseEvent.MOUSE_MOVED,
                local, screenX, screenY, javafx.scene.input.MouseButton.NONE, false, pick));
        javafx.event.Event.fireEvent(node, mouse(javafx.scene.input.MouseEvent.MOUSE_PRESSED,
                local, screenX, screenY, javafx.scene.input.MouseButton.PRIMARY, true, pick));
        javafx.event.Event.fireEvent(node, mouse(javafx.scene.input.MouseEvent.MOUSE_RELEASED,
                local, screenX, screenY, javafx.scene.input.MouseButton.PRIMARY, false, pick));
        javafx.event.Event.fireEvent(node, mouse(javafx.scene.input.MouseEvent.MOUSE_CLICKED,
                local, screenX, screenY, javafx.scene.input.MouseButton.PRIMARY, false, pick));
    }

    private static javafx.scene.input.MouseEvent mouse(
            javafx.event.EventType<javafx.scene.input.MouseEvent> type,
            javafx.geometry.Point2D local, double screenX, double screenY,
            javafx.scene.input.MouseButton button, boolean primaryDown,
            javafx.scene.input.PickResult pick) {
        return new javafx.scene.input.MouseEvent(type, local.getX(), local.getY(), screenX, screenY,
                button, 1, false, false, false, false, primaryDown, false, false, false, false,
                true, pick);
    }

    private void verifyExpectations(Stage stage) {
        checkSubjects(stage);
        for (String selector : expectAfter) {
            String wanted = selector.trim();
            if (!wanted.isEmpty() && !showsNow(stage, wanted)) {
                failures.add("the page does not show " + wanted
                        + " after the run, so it ended somewhere else");
            }
        }
        for (String spec : expectText) {
            int eq = spec.indexOf('=');
            if (eq < 0) {
                continue;
            }
            String id = spec.substring(0, eq).trim().replaceFirst("^#", "");
            String want = spec.substring(eq + 1).replace('+', ' ');
            javafx.scene.Node node = nodeById(stage, id);
            String actual = node == null ? "(no such field)" : fieldText(node);
            System.out.println("[ScreenShooter] check #" + id + " reads \"" + actual
                    + "\", expected \"" + want + "\"");
            if (!want.equals(actual)) {
                failures.add("#" + id + " reads \"" + actual + "\" but should read \""
                        + want + "\"");
            }
        }
    }

    private void checkSubjects(Stage stage) {
        javafx.scene.Scene scene = stage.getScene();
        if (scene == null) {
            return;
        }
        double width = scene.getWidth();
        double height = scene.getHeight();
        for (String raw : expectOnScreen) {
            String id = selector(raw.trim());
            if (id.isEmpty()) {
                continue;
            }
            javafx.scene.Node node = nodeById(stage, id);
            if (node == null) {
                failures.add("expect-on-screen — #" + id + " is not on the page");
                continue;
            }
            // Layout bounds, not bounds-in-local: the latter includes the drop shadow, so a FAB
            // sitting its normal 40px above the bottom edge measured 18px past it and failed a
            // check about whether the control is on screen.
            javafx.geometry.Bounds box = node.localToScene(node.getLayoutBounds());
            boolean inside = node.isVisible() && box.getWidth() > 0 && box.getHeight() > 0
                    && box.getMinX() >= -1 && box.getMaxX() <= width + 1
                    && box.getMinY() >= -1 && box.getMaxY() <= height + 1;
            System.out.println("[ScreenShooter] on-screen #" + id
                    + " y=" + Math.round(box.getMinY()) + ".." + Math.round(box.getMaxY())
                    + " x=" + Math.round(box.getMinX()) + ".." + Math.round(box.getMaxX())
                    + " inside " + Math.round(width) + "x" + Math.round(height)
                    + " -> " + (inside ? "yes" : "no"));
            if (!inside) {
                failures.add("expect-on-screen — #" + id + " is not fully on screen: y="
                        + Math.round(box.getMinY()) + ".." + Math.round(box.getMaxY())
                        + " of " + Math.round(height));
            }
        }
        for (String raw : expectCounts) {
            String spec = raw.trim();
            int eq = spec.lastIndexOf('=');
            if (spec.isEmpty() || eq <= 0) {
                continue;
            }
            String left = spec.substring(0, eq).trim();
            String wantText = spec.substring(eq + 1).trim();
            String[] parts = left.split(":");
            String id = selector(parts[0]);
            String styleClass = parts.length > 1 ? parts[1].trim() : "";
            boolean visibleOnly = parts.length > 2 && "visible".equals(parts[2].trim());
            javafx.scene.Node scope = id.isEmpty() ? scene.getRoot() : nodeById(stage, id);
            int got = scope instanceof javafx.scene.Parent parent
                    ? countWithClass(parent, styleClass, visibleOnly) : -1;
            System.out.println("[ScreenShooter] count #" + id + " ." + styleClass
                    + (visibleOnly ? " visible" : "") + " = " + got
                    + ", expected " + wantText);
            if (!countMatches(got, wantText)) {
                failures.add("expect-count — #" + id + " holds " + got + " ." + styleClass
                        + (visibleOnly ? " visible" : "") + ", expected " + wantText);
            }
        }
        for (String raw : expectTooltips) {
            String spec = raw.trim();
            int eq = spec.indexOf('=');
            if (spec.isEmpty() || eq <= 0) {
                continue;
            }
            String id = selector(spec.substring(0, eq));
            String want = spec.substring(eq + 1).trim();
            javafx.scene.Node node = nodeById(stage, id);
            if (node == null) {
                failures.add("expect-tooltip — #" + id + " is not on the page");
                continue;
            }
            javafx.scene.control.Tooltip tooltip = node instanceof javafx.scene.control.Control control
                    ? control.getTooltip() : null;
            if (tooltip == null) {
                for (Object value : node.getProperties().values()) {
                    if (value instanceof javafx.scene.control.Tooltip parked) {
                        tooltip = parked;
                        break;
                    }
                }
            }
            String text = tooltip == null ? null : tooltip.getText();
            System.out.println("[ScreenShooter] tooltip #" + id + " disabled=" + node.isDisabled()
                    + " text=\"" + text + "\" expected \"" + want + "\"");
            if (text == null) {
                failures.add("expect-tooltip — #" + id + " has no tooltip attached");
                continue;
            }
            if (!node.isDisabled()) {
                failures.add("expect-tooltip — #" + id + " is not disabled, so the still does not"
                        + " show a control the matrix forbids");
            }
            if (want.startsWith("permission:")) {
                String action = want.substring("permission:".length()).trim();
                String actionLabel = com.gym.ui.I18n.tr("permission.action." + action);
                String roleLabel = com.gym.ui.I18n.tr(
                        "permission.role." + com.gym.ui.SessionContext.role());
                System.out.println("[ScreenShooter] tooltip #" + id + " action label \""
                        + actionLabel + "\" role label \"" + roleLabel + "\"");
                if (!text.contains(actionLabel)) {
                    failures.add("expect-tooltip — #" + id + " does not carry the action label \""
                            + actionLabel + "\": \"" + text + "\"");
                }
                if (!text.contains(roleLabel)) {
                    failures.add("expect-tooltip — #" + id + " does not carry the role label \""
                            + roleLabel + "\": \"" + text + "\"");
                }
            } else if (!text.contains(want)) {
                failures.add("expect-tooltip — #" + id + " reads \"" + text
                        + "\", expected to contain \"" + want + "\"");
            }
        }
    }

    private static boolean countMatches(int got, String want) {
        try {
            if (want.endsWith("+")) {
                return got >= Integer.parseInt(want.substring(0, want.length() - 1).trim());
            }
            if (want.startsWith(">=")) {
                return got >= Integer.parseInt(want.substring(2).trim());
            }
            if (want.startsWith("<=")) {
                return got <= Integer.parseInt(want.substring(2).trim());
            }
            if (want.startsWith(">")) {
                return got > Integer.parseInt(want.substring(1).trim());
            }
            if (want.startsWith("<")) {
                return got < Integer.parseInt(want.substring(1).trim());
            }
            return got == Integer.parseInt(want.trim());
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private static int countWithClass(javafx.scene.Parent parent, String styleClass, boolean visibleOnly) {
        int count = 0;
        for (javafx.scene.Node child : parent.getChildrenUnmodifiable()) {
            if (child.getStyleClass().contains(styleClass) && (!visibleOnly || child.isVisible())) {
                count++;
            }
            if (child instanceof javafx.scene.Parent nested) {
                count += countWithClass(nested, styleClass, visibleOnly);
            }
        }
        return count;
    }

    private static boolean showsNow(Stage stage, String selector) {
        return stage.getScene() != null && stage.getScene().lookup(selector) != null;
    }

    private static String fieldText(javafx.scene.Node node) {
        if (node instanceof io.m3fx.controls.button.M3Button button) {
            return button.getText();
        }
        if (node instanceof javafx.scene.control.Labeled labeled) {
            return labeled.getText();
        }
        if (node instanceof javafx.scene.control.TextInputControl input) {
            return input.getText();
        }
        if (node instanceof io.m3fx.controls.textfield.M3TextField field) {
            return field.getInput().getText();
        }
        if (node instanceof javafx.scene.Parent parent) {
            for (javafx.scene.Node child : parent.getChildrenUnmodifiable()) {
                String text = fieldText(child);
                if (text != null) {
                    return text;
                }
            }
        }
        return null;
    }

    private void typeForRobot(Stage stage, javafx.scene.robot.Robot robot, String step)
            throws Exception {
        int eq = step.indexOf('=');
        if (eq < 0) {
            throw new IllegalArgumentException("type needs #fxId=text");
        }
        String fxId = step.substring(0, eq).trim();
        String text = step.substring(eq + 1);
        javafx.scene.Node control = awaitNode(stage, fxId, ACT_NODE_WAIT_MS);
        if (control == null) {
            throw new IllegalArgumentException("no node with fx:id " + fxId + " after waiting "
                    + (ACT_NODE_WAIT_MS / 1000) + "s");
        }
        javafx.scene.Node input = inputOf(control);
        java.util.concurrent.FutureTask<Boolean> focused =
                new java.util.concurrent.FutureTask<>(() -> {
                    input.requestFocus();
                    return holdsFocus(control);
                });
        javafx.application.Platform.runLater(focused);
        if (!focused.get(5, java.util.concurrent.TimeUnit.SECONDS)) {
            clickForRobot(stage, robot, fxId, false);
            Thread.sleep(250);
            java.util.concurrent.FutureTask<Boolean> afterClick =
                    new java.util.concurrent.FutureTask<>(() -> holdsFocus(control));
            javafx.application.Platform.runLater(afterClick);
            if (!afterClick.get(5, java.util.concurrent.TimeUnit.SECONDS)) {
                failures.add("act type #" + fxId + " — neither focus nor the click reached it, so \""
                        + text + "\" never reached the field");
                return;
            }
        }
        javafx.application.Platform.runLater(() -> {
            robot.keyPress(javafx.scene.input.KeyCode.CONTROL);
            robot.keyPress(javafx.scene.input.KeyCode.A);
            robot.keyRelease(javafx.scene.input.KeyCode.A);
            robot.keyRelease(javafx.scene.input.KeyCode.CONTROL);
        });
        Thread.sleep(200);
        for (char c : text.toCharArray()) {
            javafx.scene.input.KeyCode code = keyFor(c);
            javafx.application.Platform.runLater(() -> {
                robot.keyPress(code);
                robot.keyRelease(code);
            });
            Thread.sleep(60);
        }
        Thread.sleep(200);
        java.util.concurrent.FutureTask<String> read =
                new java.util.concurrent.FutureTask<>(() -> fieldText(control));
        javafx.application.Platform.runLater(read);
        String actual = read.get(5, java.util.concurrent.TimeUnit.SECONDS);
        System.out.println("[ScreenShooter] act type #" + fxId + " \"" + text + "\" -> \""
                + actual + "\"");
        if (!text.equals(actual)) {
            failures.add("act type #" + fxId + " left the field as \"" + actual
                    + "\" instead of \"" + text + "\"");
        }
    }

    private static javafx.scene.Node inputOf(javafx.scene.Node node) {
        if (node instanceof io.m3fx.controls.textfield.M3TextField field) {
            return field.getInput();
        }
        return node;
    }

    private void pressKey(javafx.scene.robot.Robot robot, String name) throws InterruptedException {
        javafx.scene.input.KeyCode code = javafx.scene.input.KeyCode.valueOf(
                name.toUpperCase(java.util.Locale.ROOT));
        javafx.application.Platform.runLater(() -> {
            robot.keyPress(code);
            robot.keyRelease(code);
        });
    }

    private static javafx.scene.input.KeyCode keyFor(char c) {
        if (c >= '0' && c <= '9') {
            return javafx.scene.input.KeyCode.valueOf("DIGIT" + c);
        }
        if (c >= 'a' && c <= 'z') {
            return javafx.scene.input.KeyCode.valueOf(String.valueOf(Character.toUpperCase(c)));
        }
        if (c >= 'A' && c <= 'Z') {
            return javafx.scene.input.KeyCode.valueOf(String.valueOf(c));
        }
        return switch (c) {
            case '.' -> javafx.scene.input.KeyCode.PERIOD;
            case '-' -> javafx.scene.input.KeyCode.MINUS;
            case ' ' -> javafx.scene.input.KeyCode.SPACE;
            default -> throw new IllegalArgumentException("no key for '" + c + "'");
        };
    }

    private String pickQuery(String mode) {
        if (!"number".equals(mode)) {
            return lookupQuery(mode);
        }
        try {
            com.gym.ui.Data.ensureReady();
            java.util.List<com.gym.model.Customer> directory =
                    new com.gym.dao.CustomerDao().findAll();
            for (com.gym.model.Customer customer : directory) {
                String phone = customer.getPhone() == null ? "" : customer.getPhone();
                if (phone.length() < 6 || customer.getId() <= 1) {
                    continue;
                }
                String fragment = phone.substring(phone.length() - 6);
                int hits = 0;
                for (com.gym.model.Customer other : directory) {
                    String otherPhone = other.getPhone() == null ? "" : other.getPhone();
                    if (otherPhone.contains(fragment)) {
                        hits++;
                    }
                }
                if (hits == 1) {
                    return fragment;
                }
            }
        } catch (Exception ex) {
        }
        return lookupQuery(mode);
    }

    private String lookupQuery(String mode) {
        boolean byNumber = "number".equals(mode);
        boolean explicit = !byNumber && !"name".equals(mode);
        if (explicit) {
            return mode;
        }
        try {
            com.gym.ui.Data.ensureReady();
            java.util.List<com.gym.model.Customer> directory =
                    new com.gym.dao.CustomerDao().findAll();
            if (byNumber) {
                for (com.gym.model.Customer customer : directory) {
                    String phone = customer.getPhone() == null ? "" : customer.getPhone();
                    if (phone.length() >= 4) {
                        return phone.substring(0, 4);
                    }
                }
            } else {
                for (com.gym.model.Customer customer : directory) {
                    String name = customer.getFullName() == null ? "" : customer.getFullName();
                    for (int start = 0; start + 2 <= name.length(); start++) {
                        for (int len = 2; len <= 4 && start + len <= name.length(); len++) {
                            String fragment = name.substring(start, start + len);
                            if (!fragment.matches("[A-Za-z]+")) {
                                continue;
                            }
                            int hits = 0;
                            for (com.gym.model.Customer other : directory) {
                                String otherName =
                                        other.getFullName() == null ? "" : other.getFullName();
                                if (otherName.toLowerCase(java.util.Locale.ROOT)
                                        .contains(fragment.toLowerCase(java.util.Locale.ROOT))) {
                                    hits++;
                                }
                            }
                            if (hits >= 2 && hits <= 5) {
                                return fragment;
                            }
                        }
                    }
                }
            }
        } catch (Exception ex) {
            failures.add("payment lookup query: " + ex);
        }
        return byNumber ? "010" : "a";
    }

    private static final java.util.ArrayDeque<String> RECENT_MUTATIONS = new java.util.ArrayDeque<>();

    private static void recordMutation(String text) {
        synchronized (RECENT_MUTATIONS) {
            RECENT_MUTATIONS.addLast(text);
            while (RECENT_MUTATIONS.size() > 6) {
                RECENT_MUTATIONS.removeFirst();
            }
        }
    }

    private static final String WATCHED = "capture.mutation.watched";

    private void installMutationWatch(javafx.scene.Scene scene) {
        Thread.currentThread().setUncaughtExceptionHandler((thread, error) -> {
            System.out.println("[ScreenShooter] FX thread threw: " + error);
            synchronized (RECENT_MUTATIONS) {
                int at = RECENT_MUTATIONS.size();
                for (String mutation : RECENT_MUTATIONS) {
                    System.out.println("[ScreenShooter] mutation " + at-- + " before the throw: "
                            + mutation);
                }
                if (RECENT_MUTATIONS.isEmpty()) {
                    System.out.println("[ScreenShooter] no scene-graph list mutation recorded");
                }
            }
            error.printStackTrace(System.out);
        });
        if (scene != null && scene.getRoot() != null) {
            watchNode(scene.getRoot());
        }
        System.out.println("[ScreenShooter] watching scene-graph mutations");
    }

    private static void watchNode(javafx.scene.Node node) {
        if (node == null || node.getProperties().containsKey(WATCHED)) {
            return;
        }
        node.getProperties().put(WATCHED, Boolean.TRUE);
        node.getStyleClass().addListener(
                (javafx.collections.ListChangeListener<String>) change ->
                        recordMutation("style classes of " + describeNode(node) + " " + change));
        if (node instanceof javafx.scene.Parent parent) {
            parent.getChildrenUnmodifiable().addListener(
                    (javafx.collections.ListChangeListener<javafx.scene.Node>) change -> {
                        recordMutation("children of " + describeNode(parent) + " " + change);
                        while (change.next()) {
                            for (javafx.scene.Node added : change.getAddedSubList()) {
                                watchNode(added);
                            }
                        }
                    });
            for (javafx.scene.Node child : parent.getChildrenUnmodifiable()) {
                watchNode(child);
            }
        }
    }

    private static String describeNode(javafx.scene.Node node) {
        StringBuilder text = new StringBuilder(node.getClass().getSimpleName())
                .append(node.getId() == null ? "" : "#" + node.getId())
                .append(node.getStyleClass());
        javafx.scene.Node above = node.getParent();
        for (int depth = 0; above != null && depth < 5; depth++) {
            text.append(" < ").append(above.getClass().getSimpleName())
                    .append(above.getId() == null ? "" : "#" + above.getId())
                    .append(above.getStyleClass());
            above = above.getParent();
        }
        return text.toString();
    }

    private void writeSnapshot(Stage stage, Capture capture, String nameSuffix) throws Exception {
        Parent root = stage.getScene().getRoot();
        WritableImage image;
        if (screenCapture) {
            javafx.scene.robot.Robot robot = new javafx.scene.robot.Robot();
            javafx.geometry.Rectangle2D screen = javafx.stage.Screen.getPrimary().getBounds();
            double left = screen.getMinX();
            double top = screen.getMinY();
            double right = screen.getMaxX();
            double bottom = screen.getMaxY();
            image = robot.getScreenCapture(null, new javafx.geometry.Rectangle2D(
                    left, top, right - left, bottom - top));
            System.out.println("[ScreenShooter] screen capture " + Math.round(left) + ","
                    + Math.round(top) + " " + Math.round(right - left) + "x"
                    + Math.round(bottom - top));
        } else {
            image = root.snapshot(null, null);
        }
        int width = (int) image.getWidth();
        int height = (int) image.getHeight();
        int[] pixels = new int[width * height];
        image.getPixelReader().getPixels(0, 0, width, height,
                PixelFormat.getIntArgbInstance(), pixels, 0, width);
        BufferedImage buffered = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        buffered.setRGB(0, 0, width, height, pixels, 0, width);
        if (nameSuffix.isEmpty()) {
            beforePixels = pixels;
        } else if (nameSuffix.equals(lateSuffix) && !actionScript.isEmpty() && beforePixels != null
                && java.util.Arrays.equals(beforePixels, pixels)) {
            failures.add(capture.shot() + lateSuffix
                    + " — the interaction changed nothing on screen, so the still proves nothing");
        }
        if (!failures.isEmpty()) {
            banner(buffered);
        }
        Path file = outDir.resolve(capture.shot() + nameSuffix + ".png");
        ImageIO.write(buffered, "png", file.toFile());
        written.add(file);
    }

    private int[] beforePixels;

    private void banner(BufferedImage image) {
        java.awt.Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,
                    java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setFont(new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.BOLD, 20));
            java.awt.FontMetrics metrics = g.getFontMetrics();
            int lineHeight = metrics.getHeight() + 4;
            int shown = Math.min(5, failures.size());
            int band = Math.min(image.getHeight(), 16 + lineHeight * (shown + 1));
            g.setColor(new java.awt.Color(0xB3, 0x1B, 0x1B));
            g.fillRect(0, 0, image.getWidth(), band);
            g.setColor(java.awt.Color.WHITE);
            g.drawString("CAPTURE FAILED — " + failures.size() + " problem(s)",
                    16, 12 + metrics.getAscent());
            int y = 12 + metrics.getAscent() + lineHeight;
            for (String failure : failures.subList(0, shown)) {
                String line = failure;
                while (metrics.stringWidth(line) > image.getWidth() - 32 && line.length() > 8) {
                    line = line.substring(0, line.length() - 8);
                }
                g.drawString(line, 16, y);
                y += lineHeight;
            }
        } finally {
            g.dispose();
        }
    }

    private void finish(Stage stage) {
        stage.close();
        System.out.println("[ScreenShooter] wrote " + written.size() + " captures to "
                + outDir.toAbsolutePath());
        for (String failure : failures) {
            System.err.println("[ScreenShooter] FAILURE " + failure);
        }
        if (!failures.isEmpty()) {
            System.err.println("[ScreenShooter] " + failures.size() + " capture(s) failed — "
                    + "review the list above before trusting the matrix.");
            System.exit(1);
        }
        Platform.exit();
    }

    public static void main(String[] args) {
        com.gym.ui.SessionContext.signedIn("capture", com.gym.model.StaffRole.ADMIN);
        launch(args);
    }
}
