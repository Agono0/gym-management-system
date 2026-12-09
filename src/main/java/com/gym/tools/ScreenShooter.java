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

/**
 * Dev-only visual regression tool (QA lane): snapshots every screen and the app shell
 * into PNGs so the multi-agent review loop can compare renders against the M3 spec notes and the
 * anti-slop checklist without manually clicking through the app.
 *
 * <p>Run with {@code ./gradlew screenshots}; output lands in
 * {@code build/screens/<screen>_<theme>_w<width>.png}, with the gallery page written as
 * {@code gallery-analytics_<theme>_w<width>.png} because it is not a gym screen. Optional flags:
 * {@code --widths=1280}, {@code --themes=dark,light}, {@code --screens=dashboard,customer-list},
 * {@code --settle=2500}, plus an unprefixed argument to override the output directory.
 *
 * <p>Populated captures: {@code --trainer=1} loads coach 1 into the trainer profile,
 * {@code --customer=1} loads M-0001 into the member profile, {@code --medical=1} selects
 * member 1 in the medical console, and {@code --dossier=1} opens the clinical-dossier side
 * sheet over the trainer profile. The medical console and the dossier are different surfaces:
 * {@code --medical} photographs the console itself (its own picker, its own record), while
 * {@code --dossier} photographs what a coach's profile shows when it opens the same record. A
 * single {@code --medical} value used to do both, which covered the trainer profile with the
 * side sheet and left the console itself never photographed with a record loaded.
 *
 * <p>Three environment traps, each of which looks like a defect in the screen:
 * <ul>
 *   <li><b>No display.</b> Run the suite under {@code xvfb-run -a}; without a display
 *       {@code AttendanceProfileFxmlReflowTest} fails in {@code @BeforeAll} with
 *       "Unable to open DISPLAY", which reads as a red test rather than a headless environment.</li>
 *   <li><b>No slf4j-api on the classpath.</b> Running the shooter by hand with only
 *       {@code sqlite-jdbc} makes the driver class fail to initialise, and every screen then says
 *       "Could not connect to SQLite database", which is indistinguishable from an empty state.
 *       Add {@code slf4j-api} or the render is worthless.</li>
 *   <li><b>No stylesheets and no theme.</b> A probe that renders a screen has to apply
 *       {@code M3Stylesheets} and the theme first, or it photographs a component that is not the
 *       one shipping: the floated field label lives in {@code m3fx.css}, so a bare probe draws the
 *       prompt over the value and reports a bug nobody can see in the app. Same class as a still
 *       that misses its subject - a probe that cannot see its subject looks like proof.</li>
 * </ul>
 *
 * <p>Settle: each capture waits {@code --settle} ms (default 2500) before the snapshot so springs
 * and async loads finish. At 900 ms a floating label is still travelling to its floated position,
 * which reads as a label overlapping its own value.
 *
 * <p>Implementation notes: the stage is shown at opacity 0 purely so JavaFX runs real layout and
 * CSS pulses — node snapshots ignore stage opacity. Pixels transfer through the
 * {@link WritableImage} reader (no javafx.swing dependency). Every capture is isolated in
 * try/catch so one broken screen cannot stop the rest of the matrix; failures are summarized on
 * stderr when the run finishes.
 */
public final class ScreenShooter extends Application {

    /** Per-capture settle in ms before the snapshot; --settle= overrides the property.
     *  900 ms is too short: a floating label is still mid-spring and reads as an
     *  overlap. 2500 ms lets every spring and async load finish. */
    private static long screenSettleMs = Long.getLong("shooter.settleMs", 2500L);
    private static final long SHELL_SETTLE_MS = 1_000; // shell-with-dashboard runs an enter animation

    /** m3fx type-scale classes and their px sizes: the 200% pass doubles these. */
    private static final String[][] TYPE_SCALE = {
        {"headline-large", "32"}, {"headline-medium", "28"}, {"headline-small", "24"},
        {"title-large", "32"}, {"title-medium", "16"}, {"title-small", "14"},
        {"body-large", "16"}, {"body-medium", "14"}, {"body-small", "12"},
        {"label-large", "14"}, {"label-medium", "12"}, {"label-small", "11"}
    };

    private static final String SHELL_DASHBOARD_KEY = "shell-dashboard";
    /** The shell's own screen key: the page the command palette navigates inside. */
    private static final String APP_SHELL_KEY = "app-shell";
    /**
     * The Cyber Analytics page, which is built in Java rather than from FXML and so cannot join the
     * {@link Screen} registry (every entry there is a screen the editor can round-trip). It gets a
     * capture key of its own instead: without one the page was never photographed, which is how its
     * charts kept invented numbers for as long as they did.
     */
    private static final String ANALYTICS_KEY = "analytics";
    /** Shot-name prefix that marks the gallery capture as gallery, not a gym surface. */
    private static final String GALLERY_SHOT_PREFIX = "gallery-";
    /**
     * The launch gate (splash and login card). It is not a {@link Screen} either: it is an overlay
     * the gate controller attaches to the shell's scene root, so it can only be photographed once a
     * scene exists. Nothing in the capture set covered it, which is how it kept its own hand-timed
     * motion while every other surface moved onto the shared helpers.
     */
    private static final String LAUNCH_GATE_KEY = "launch-gate";

    /**
     * Every catalog symbol on one page, each beside the label it is used with. A name is a claim
     * about a glyph, and the only way to check the claim is to look at the drawing: a still of the
     * catalog answers "does this name draw that symbol" without trusting the name.
     */
    private static final String ICON_SHEET_KEY = "icon-sheet";

    private com.gym.controller.LaunchGateController pendingGate;
    private final List<String> failures = new ArrayList<>();
    private final List<Path> written = new ArrayList<>();
    private Path outDir = Path.of("build", "screens");
    private int[] widths = {1024, 1280, 1600};
    private boolean[] darkFlags = {true, false};
    private List<String> screenFilter = List.of();
    /** Text scale (--scale=2 renders the 200% type scale); 1.0 is the shipped scale. */
    private double textScale = 1.0;

    /** Fixed capture height (--height=800); 0 keeps the legacy width * 0.625 ratio. */
    private int fixedHeight = 0;

    private int heightFor(int width) {
        return fixedHeight > 0 ? fixedHeight : Math.round(width * 0.625f);
    }

    private int trainerId = -1;
    private int trainerTab;
    /** Medical console selection (--medical=): the member whose record the console renders. */
    private int medicalId;

    /** Opens the sell picker with no plan fixed, so a still can show its two steps. */
    private boolean sellPicker;
    /** Clinical-dossier side sheet over the trainer profile (--dossier=). */
    private int dossierId;
    /** Seeded-member capture for the member profile (--customer=1 loads M-0001). */
    private int customerId;
    /** Opens the membership inspector sheet on the first loaded agreement (--membership-sheet). */
    private boolean membershipSheet;
    private boolean paletteShowcase;
    private boolean memberDialog;
    /** Records the seeded admin as the signed-in operator (--signin-admin). */
    private boolean signInAsAdmin;
    /** Records the seeded manager as the signed-in operator (--signin-manager). */
    private boolean signInAsManager;

    /**
     * Records the last scene-graph list mutation, so a crash thrown inside a JavaFX pulse can name
     * the node it was working on (--watch-mutations). A trace that stops at Node.processCSS names
     * no application code, and a get() past the end of a list that shrank mid-pass only makes sense
     * beside the mutation that shrank it.
     */
    private boolean watchMutations;
    /** Records the seeded staff member as the signed-in operator (--signin-staff). */
    private boolean signInAsStaff;

    /**
     * Photographs the screen framebuffer rather than the scene (--screen-capture). A tooltip is a
     * popup in its own window, so no scene snapshot can hold one: the pixels have to come from the
     * display the popup is drawn on.
     */
    private boolean screenCapture;

    /** Tooltip assertions, node id then expected text (--expect-tooltip=#id=text). */
    private List<String> expectTooltips = List.of();

    /** Scroll the photographed page to its end (--scroll-bottom), so a tall page shows its last card. */
    private boolean scrollBottom;

    /** Reveal the login password (--reveal-password): typed, then the eye is pressed. */
    private boolean revealPassword;

    /** A second photograph of one screen, taken later (--late-shot=), so a still can show motion. */
    private String lateShotKey;

    /** How long after the first photograph the second one is taken (--late-delay=, ms). */
    private long lateDelayMs = 1500;

    /** Types into the payment lookup field (--payment-lookup=name|number) to show its suggestions. */
    private String paymentLookup;
    private String paymentPick;
    /** Picks the first member with this standing instead of naming an id (--customer-standing). */
    private String customerStanding;
    /** The standing to store on that member's agreement before the still (--standing-setup). */
    private String standingSetup;
    /** The member the standing flag resolved, and their newest agreement. */
    private int standingCustomerId;
    private int standingMembershipId;
    /** Types a phone prefix and moves the suggestion highlight (--payment-move) for a still. */
    private boolean paymentMoved;
    /** Shows the floor map's own status message (--floor-status) for a still. */
    private boolean floorStatus;

    /** Types into the attendance gateway field (--attendance-lookup=name|number). */
    private String attendanceLookup;

    /** Types into Quick Command and activates the first row (--quickcommand=), then photographs it. */
    private String quickCommand;

    /**
     * Edits one asset's status through the equipment inspector and photographs the ledger after
     * the write (--equipment-status=assetId). The row has to show the new status: that is the one
     * thing a stale table cannot fake.
     */
    private String equipmentStatus;

    /**
     * Leaves one status chip on the schedule page (--schedule-filter=confirmed|requested|
     * cancelled) and reloads, so a still shows the filter actually filtering the grid.
     */
    private String scheduleFilter;

    /**
     * Applies a custom window to the schedule page (--schedule-range=from:to). Either side is a
     * yyyy-MM-dd date or a day offset from today (-3, +10), so a capture can sit around the
     * seeded sessions instead of a fixed calendar day.
     */
    private String scheduleRange;

    /**
     * Sells a plan on the dashboard capture (--sell-plan=MONTHLY|QUARTERLY|YEARLY): the first
     * still is the figure before the sale, the second the same live page after it.
     */
    private String sellPlan;

    /**
     * Sells one plan before a screen is built (--sale-before=MONTHLY), so a still shows a page
     * that was opened after a sale the way a user sees it after walking over from plans.
     */
    private String saleBefore;

    /** Set once the --sale-before plan is sold, so a multi-capture run sells exactly one. */
    private boolean saleBeforeDone;

    /**
     * Renews a live agreement between the two stills of a run (--renew-membership), so the pair
     * shows the expiry before and after the term is stacked.
     */
    private boolean renewMembership;

    /** Suffix of the late snapshot (--late-shot); the dashboard sale run names it after. */
    private String lateSuffix = "_late";

    /** Runs just before the late snapshot's pause, for state that has to change between stills. */
    private Runnable pendingLateState;

    /**
     * Scripted interactions between the two stills of a run (--act=), so the second still shows
     * what a click or a keystroke actually did instead of a log line that says a property was set.
     * Steps are separated by {@code ;}: {@code click:#fxId}, {@code type:#fxId=text},
     * {@code key:ENTER}, {@code wait:800}. The script runs on its own thread, so the FX thread is
     * free to deliver the very events it is sending.
     */
    private List<String> actionScript = List.of();

    /** The thread running the --act script, kept so the late still can wait for it. */
    private volatile Thread actionWorker;

    /** How long the late still waits for the act script before it fails the run. */
    private static final long ACTION_JOIN_MS = 60_000L;

    /**
     * Selectors the page has to show once the script has run (--expect-after=#id,#id2). A click that
     * lands on the wrong page still leaves a still behind; this is what stops that still passing as
     * proof of the navigation it was meant to show.
     */
    private List<String> expectAfter = List.of();
    /**
     * Selectors the page must already show when the act script starts (--expect-before=#a,#b). A
     * capture that begins on the wrong page otherwise photographs it, and a click that never had a
     * target reads as a click that did nothing.
     */
    private List<String> expectBefore = List.of();

    /**
     * What a field has to read once the run is done (--expect-text=#id=value). This is the check
     * that turns "the save probably worked" into something a still and a red run can settle: the
     * value on screen is compared with the value the run asked for.
     */
    private List<String> expectText = List.of();
    /**
     * Nodes to interrogate before and after the act script (--probe=#a,#b). A still cannot tell a
     * click that landed and did nothing from one that never landed, so the probe prints what each
     * node actually is and what changed about it.
     */
    private List<String> probeIds = List.of();

    /**
     * Property assertions a step declares for itself (--expect-prop=#id.prop=value,...). A step
     * that declares none passes on "the click reached the control" alone: judging a momentary
     * button by a toggle flag it never had made a working click look like a failure.
     */
    private List<String> expectProps = List.of();

    private String focusAfterId = "";

    /**
     * How long a --expect-prop may take to come true before the step fails. A single read 400ms
     * after the act cannot tell a slow refresh from a screen that never changed; --prop-wait=
     * overrides the window.
     */
    private static long propWaitMs = 8000L;
    /** Nodes that must be inside the visible viewport when the still is written. */
    private List<String> expectOnScreen = List.of();
    /** Node counts the page must hold when the still is written: scope:styleClass[:visible]=N. */
    private List<String> expectCounts = List.of();
    /** How long an act step waits for its node to be attached before calling it missing. */
    private static final long ACT_NODE_WAIT_MS = 20_000L;

    /**
     * Photographs a page inside the app shell instead of on its own (--shell-screen=trainer-profile),
     * reached through the rail the way the roster's Open button reaches it. Only that shape can
     * show shell navigation, such as the dossier's back arrow, doing its job.
     */
    private String shellScreen;

    /** The screen controller the current capture built, so a late step can reach its page. */
    private Object pageController;

    /** The dashboard's revenue before the capture sale, to prove the second still moved. */
    private double revenueBeforeSale = Double.NaN;

    /** Renames a still (--shot-tag=nav_ar), for a run whose name is the question it answers. */
    private String shotTag;

    /**
     * Paints the right-to-left faces in another Arabic family (--arabic-face=cairo|noto|plex),
     * so the same screen can be photographed in each candidate. The shipped family is Cairo and
     * needs no flag; the other two are stills-only faces under {@code /fonts/compare/}.
     */
    private String arabicFace;

    /**
     * Set when a page state has to finish before the snapshot: the settle step re-checks it and
     * shoots only once it answers true (or records a failure when it never does).
     */
    private java.util.function.BooleanSupplier pendingPageReady;

    /**
     * The palette the capture runs in (--palette=teal, or --palette=custom:#0f6e5c). It goes
     * through {@link ThemeManager#selectPalette}, the same call Settings makes, so a still can
     * prove a colour change that needs no restart.
     */
    private String palette;

    /** Prefixes the shot name as theme_&lt;screen&gt;_&lt;label&gt; (--theme-shot=a). */
    private String themeShot;

    /** The characters the revealed-login shot types. Not a real credential. */
    private static final String CAPTURE_PASSWORD = "GymPass2026";

    /** A page state to apply once the scene exists (a dialog cannot open before then). */
    private Runnable pendingPageState;

    /** One render: a screen key at one theme/width combination. */
    private record Capture(String shot, String key, boolean dark, int width) {}

    @Override
    public void start(Stage stage) throws Exception {
        parseArgs(getParameters().getRaw());
        // A capture is a still: springs and decorative loops must be at their end state, not at
        // whatever phase the settle timer caught. Reduced motion makes the library snap instead of
        // easing, which is what makes two runs of the same build byte-identical.
        io.m3fx.core.token.MotionTokens.setReducedMotion(true);
        Files.createDirectories(outDir);
        // ThemeManager remembers the chosen theme on disk. Point it at a throwaway file for the
        // run: photographing a theme must never rewrite the developer's own saved choice.
        ThemeManager.install(new ThemePreferences(
                Files.createTempFile("screenshooter-preferences-", ".properties")));

        List<Capture> captures = buildCaptures();
        System.out.println("[ScreenShooter] rendering " + captures.size()
                + " captures into " + outDir.toAbsolutePath());

        stage.setOpacity(0);
        stage.show();
        renderNext(stage, captures, 0);
    }

    /** Parses the optional {@code --key=value} flags; an unprefixed arg overrides the output dir. */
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
            } else if ("--floor-status".equals(arg)) {
                floorStatus = true;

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
        // Rule 15 gates the medical console on the signed-in operator, and the shell records that
        // operator on sign-in (AppShellController.setSignedInUser). A capture run has no gate, so
        // the harness records the seeded admin the same way: without it the medical record can
        // only ever be photographed as the restricted state.
        if (signInAsAdmin || signInAsManager || signInAsStaff) {
            com.gym.ui.SessionContext.signedIn(signedInName(), signedInRole());
        } else {
            com.gym.ui.SessionContext.signedOut();
        }
    }

    /**
     * Resolves the first member whose standing is the one the shot names, and their newest
     * agreement: a still about a suspended or cancelled member should say so in its arguments
     * rather than carry an id that only this seed knows.
     */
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

    /** The operator name the harness signs in with (--signin-admin). */
    private String signedInName() {
        if (signInAsStaff) {
            return "Omar Adel";
        }
        return signInAsManager ? "Hala Fathy" : "Nour El-Sayed";
    }

    /** The role the harness signs in with: the seeded administrator, manager or staff member. */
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

    /**
     * Builds the full matrix: every registry screen plus the shell with the dashboard preloaded
     * (the state reviewers actually care about), across every theme × width combination.
     */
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
        // The analytics page is the m3fx gallery, not a gym screen: it ships in the same capture set
        // only so the charts have a photograph at all. Prefixing the shot name keeps it from being
        // counted as an app surface by anyone reviewing the output.
        String shot = ANALYTICS_KEY.equals(key) ? GALLERY_SHOT_PREFIX + key
                : (quickCommand != null && APP_SHELL_KEY.equals(key) ? "quickcommand" : key);
        if (themeShot != null) {
            // The same screen in another palette: its own name keeps it from overwriting the
            // plain shot of that screen.
            shot = "theme_" + key + "_" + themeShot;
        }
        return shot + stateSuffix(key) + "_" + (dark ? "dark" : "light") + "_w" + width + scaleSuffix;
    }

    /**
     * Reads a {@code from:to} window where either side is a {@code yyyy-MM-dd} date or a day
     * offset from today ({@code -3} or {@code +10}).
     *
     * @param value the flag value
     * @return the two dates, or null when the value is not a window
     */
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

    /** The state a flag puts a screen in, so a state capture never overwrites the plain one. */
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
        // Loaded-record states land under their own names so they never overwrite the default
        // shot of the same screen.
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

    /** Writes the stylesheet that scales every m3fx type class (same table glassAb uses). */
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

    /** Renders captures sequentially, giving each one settle pulse so CSS/layout/glass settle. */
    private void renderNext(Stage stage, List<Capture> captures, int index) {
        if (index >= captures.size()) {
            finish(stage);
            return;
        }
        Capture capture = captures.get(index);
        try {
            // A screen that shows the theme in force (Settings) reads ThemeManager, so the
            // harness selects the theme it is photographing instead of only painting it on.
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
            // Mirror the scene for right-to-left locales (Arabic captures) and use the bundled
            // Arabic face, exactly like the production shell does.
            root.setNodeOrientation(com.gym.ui.I18n.nodeOrientation());
            com.gym.ui.I18n.applyFontFamily(root);
            stage.setScene(scene);
            if (watchMutations) {
                installMutationWatch(scene);
            }
            stage.setWidth(capture.width());
            stage.setHeight(heightFor(capture.width()));
            if (screenCapture) {
                // A popup opens beside its control, and a tooltip on a right-hand control would run
                // off the display and be clipped in the image. The window sits at the top-left of
                // the screen for these runs so the popup has somewhere to go; nothing about the
                // page's own layout depends on where the window is.
                stage.setX(0);
                stage.setY(0);
            }
            // A window the X server does not really have on screen is a window it cannot hit-test a
            // click against. Snapshot-only runs stay invisible; a run that has to be clicked keeps
            // the window live, and its stills are node snapshots, so they look the same either way.
            stage.setOpacity(actionScript.isEmpty() ? 0 : 1);
            if (pendingPageState != null) {
                Runnable state = pendingPageState;
                pendingPageState = null;
                // Two pulses: the first lets the scene lay the page out, the second opens the
                // dialog onto a layer that has real bounds, so the settle pause then covers it.
                javafx.application.Platform.runLater(() ->
                        javafx.application.Platform.runLater(() -> runWhenWindowed(stage, state, 0)));
            }
            if (pendingGate != null) {
                // The gate needs a live scene root to attach its overlay to, so it goes on after
                // setScene rather than in buildRoot; the settle pause covers its entry fade.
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

    /**
     * Runs a capture's page state once the page is in a window. A typeahead only anchors its list
     * to a field that is on screen, so a state that runs before the scene has a window produces a
     * still of the page with nothing open. Prints what it found, so a run can say which happened.
     */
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

    /** How long a page state may take before the still is taken anyway, with a recorded failure. */
    private static final int PAGE_READY_RETRIES = 60;
    private static final long PAGE_READY_STEP_MS = 120;

    /**
     * Takes the still once the page state has finished. A status edit is written on a background
     * task, and photographing before it lands would show the row the capture exists to disprove.
     */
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
            // Async screen loads (Data.loadAsync) can momentarily collapse the root's
            // layout height (the loading state's pref is small), which produced sliver
            // captures; force the root back to the capture size before snapping.
            Parent root = stage.getScene().getRoot();
            root.resize(capture.width(), heightFor(capture.width()));
            root.applyCss();
            if (scrollBottom) {
                scrollToBottom(root);
            }
            // A run with no script has no second still to check after: what it claims to show is
            // already on screen, so the expectations are settled here.
            if (actionScript.isEmpty()) {
                verifyExpectations(stage);
                if (!expectProps.isEmpty()) {
                    // No interaction to wait for, so each property is read once, right here.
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
                // The same live scene, photographed again a moment later: one still cannot show
                // that a control has stopped moving, two frames of the same page can.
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
                        // Checked here, on the frame that is about to be written: what the run
                        // promised to show is settled against the same scene the still records,
                        // and anything it missed is stamped onto the still itself.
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

    /**
     * Scrolls the page's own scroll pane to its end. A page taller than the window hides the rest
     * of its content, and the dock or the viewport edge can only be judged from a photograph of
     * the page at its end, not from its top.
     */
    private static void scrollToBottom(Parent root) {
        if (root.lookup("#pageScroll") instanceof javafx.scene.control.ScrollPane pane) {
            pane.setVvalue(1.0);
            pane.applyCss();
            pane.layout();
        }
    }

    /**
     * The catalog contact sheet: every symbol, its name, and the label the rail uses it with, so a
     * still can answer whether a name draws the glyph it claims instead of trusting the name.
     *
     * @return the sheet as a scrollable page
     */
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

    /** Instantiates the screen controller for a capture key (registry keys or shell-dashboard). */
    private Parent buildRoot(Capture capture) throws Exception {
        if (LAUNCH_GATE_KEY.equals(capture.key())) {
            AppShellController shell = new AppShellController();
            shell.loadScreen(Screen.DASHBOARD);
            // Attached to the scene root by the settle step, once the scene exists.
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
            // A shell capture has to be the shell an operator sees: the header identity and the
            // rail come from the session, and a signed-out shell answers a cross-screen handoff
            // with the dashboard instead of the page it names, which is how a back-arrow capture
            // photographed the dashboard instead of the roster.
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
        // The role the screen will read while it builds itself, printed so a still that depends on
        // the signed-in operator can be trusted without re-deriving it from the image.
        System.out.println("[ScreenShooter] session " + capture.key() + " role="
                + com.gym.ui.SessionContext.role() + " name=" + com.gym.ui.SessionContext.name());
        // A still that claims to show a staff member's view is worth nothing if the harness was
        // signed in as somebody else, so the requested role is asserted, not assumed.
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
            // Seeded-coach capture: the roster handoff, then the requested tab (reflection keeps the
            // production controller free of a test-only tab setter).
            profile.showTrainer(new com.gym.controller.TrainerProfileController.TrainerSnapshot(
                    trainerId, "", "", 0, 0, 0, 0, ""));
            var tabsField = com.gym.controller.TrainerProfileController.class.getDeclaredField("profileTabs");
            tabsField.setAccessible(true);
            ((javafx.scene.control.TabPane) tabsField.get(profile)).getSelectionModel().select(trainerTab);
            if (dossierId > 0) {
                profile.showMedicalProfile(dossierId);
            }
        }
        if (floorStatus && controller instanceof com.gym.controller.GymFloorMapController map) {
            // The status the map shows when the shell is missing: it needs the page's own feedback
            // layer, which is the whole point of the still.
            pendingPageState = map::showOpenShellStatusForCapture;
        } else if (controller instanceof com.gym.controller.GymFloorMapController floorMap) {
            // The inspection card is the app's one glass surface with a backdrop under it, so the
            // floor map capture opens it; otherwise the pane is hidden and there is nothing to see.
            floorMap.inspectFirstPin();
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
            // The console's picker defaults to the most recently joined member, who has no record,
            // so the default capture is always the rule-3 empty state. Preselect the requested
            // member here: loadMedical() keeps a selection that is already set when its async
            // load resolves, which is the same state a picker click produces.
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
            // After setScene: the palette builds its rows against a live scene.
            pendingPageState = () -> shell.openQuickCommandForCapture(quickCommand);
        }
        if (paymentLookup != null
                && controller instanceof com.gym.controller.PaymentController payment) {
            // After setScene: the suggestion list is anchored to a field that must be in a window.
            pendingPageState = () -> payment.showLookupSuggestionsForCapture(
                    lookupQuery(paymentLookup));
        }
        if (paymentMoved
                && controller instanceof com.gym.controller.PaymentController payment) {
            // After setScene: the phone prefix opens the list, then the highlight moves down it the
            // way the arrow keys do, so the still shows the keyboard path on a real list.
            pendingPageState = () -> {
                payment.showLookupSuggestionsForCapture(lookupQuery("number"));
                payment.moveLookupHighlightForCapture(1);
            };
        }
        if (paymentPick != null
                && controller instanceof com.gym.controller.PaymentController payment) {
            // After setScene: type the prefix, pick the first suggestion, then the page's own
            // balance lookup runs; the still waits until it has resolved a customer.
            pendingPageState = () -> payment.pickSuggestionForCapture(pickQuery(paymentPick));
            pendingPageReady = payment::lookupReadyForCapture;
        }
        if (attendanceLookup != null
                && controller instanceof com.gym.controller.AttendanceController gateway) {
            // After setScene: the suggestion list is anchored to a field that must be in a window.
            pendingPageState = () -> gateway.showLookupSuggestionsForCapture(
                    lookupQuery(attendanceLookup));
        }
        if (equipmentStatus != null
                && controller instanceof com.gym.controller.EquipmentController equipment) {
            // After setScene: the press runs the page's own write path (status control -> DAO ->
            // ledger row), and the snapshot waits until the row draws the new status.
            int assetId = parseAssetId(equipmentStatus);
            pendingPageState = () -> equipment.applyStatusForCapture(assetId);
            pendingPageReady = equipment::ledgerShowsCaptureChange;
        }
        if (sellPicker
                && controller instanceof com.gym.controller.MembershipController plans) {
            // After setScene: the picker panel is built against a live scene.
            pendingPageState = plans::openSellPickerForCapture;
        }
        if (renewMembership
                && controller instanceof com.gym.controller.MembershipController plans) {
            // Two stills of the agreements table: the expiry as it stands, then the same live
            // page after the page's own renew path has stacked a term on it.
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
            // Two stills from one live page: the figure as it stands, then the same page after a
            // real sale, so the pair proves the write reaches the number the dashboard draws.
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
            // The page's own filter control: set the one status the flag names and reload, then
            // wait for that render before the snapshot.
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
            // The window the picker would apply, so a still shows a range that is not a calendar
            // week and the header label that follows it.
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
            // Deferred to the settle step, which runs after setScene: the field's input row only
            // exists once the page is in a scene.
            pendingPageState = () -> login.revealPasswordForCapture(CAPTURE_PASSWORD);
        }
        if (memberDialog && controller instanceof com.gym.controller.CustomerListController roster) {
            // The add-member dialog goes on the page's overlay layer, and a dialog shown before the
            // root is in a scene never reaches the picture: the first attempt fired the button here
            // and produced a capture identical to the plain page. Defer it to the settle step, which
            // runs after setScene, and open it the way the page's own action does.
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

    /**
     * The palette a capture runs in: the quick theme named by --palette, the custom seed after
     * {@code custom:#rrggbb}, and the palette in force when the flag is absent.
     */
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

    /** The asset id behind --equipment-status; anything unreadable falls back to the seeded row 1. */
    private static int parseAssetId(String raw) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    /**
     * Opens the membership inspector on the first agreement the roster loads. The roster fills on a
     * background task, so this polls the loaded id map on the FX thread and opens the sheet the
     * moment there is something to inspect; reflection keeps the production controller free of a
     * capture-only entry point.
     */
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

    /**
     * The name a dashboard still carries in a sale run: the pair reads before and after in the
     * file name, so the two stills sort next to each other.
     *
     * @param capture the render being photographed
     * @param when "before" or "after" the capture sale
     * @return the capture with its own shot name, or the original when this is not a sale run
     */
    /**
     * Renames a still when a run asks for its own name, so the file says what it answers.
     *
     * @param capture the render being photographed
     * @return the capture with the tag as its shot name, or the original
     */
    private Capture tagShot(Capture capture) {
        if (shotTag == null) {
            return capture;
        }
        // A run that photographs several screens needs the screen in the name, or every still in
        // the run lands on the same file. A single-screen run keeps the bare tag.
        String screen = screenFilter.size() > 1 ? "_" + capture.key() : "";
        return new Capture(shotTag + screen + "_" + (capture.dark() ? "dark" : "light")
                + "_w" + capture.width(), capture.key(), capture.dark(), capture.width());
    }

    /**
     * Paints the right-to-left faces in a candidate Arabic family. The shipped stylesheets name
     * their faces, so the override is a copy of both sheets with the family swapped, added to
     * the root last: equal-specificity rules then resolve to it.
     *
     * @param root the scene root
     * @param face "cairo", "noto" or "plex"
     */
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

    /**
     * Registers the comparison faces, which live in the app's resources rather than the
     * library's, so a capture can photograph them without them being the shipped face.
     *
     * @param files the face files under {@code /fonts/compare/}
     */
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

    /**
     * The name a renewal still carries: the pair reads before and after in the file name.
     *
     * @param capture the render being photographed
     * @param when "before" or "after" the renewal
     * @return the capture with its own shot name, or the original when this is not a renew run
     */
    private Capture renewShot(Capture capture, String when) {
        if (!renewMembership || !"membership".equals(capture.key())) {
            return capture;
        }
        return new Capture("renew_" + when + "_"
                + (capture.dark() ? "dark" : "light") + "_w" + capture.width(),
                capture.key(), capture.dark(), capture.width());
    }

    /**
     * The first live agreement in the database: a member whose expiry is still ahead, which is
     * the case a renewal has to stack on.
     *
     * @return its id, or 0 when nothing is live
     */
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

    /**
     * The name a finance still carries when it follows a sale: the page is the payments screen,
     * but the still that answers "did the sale reach finance" is named for that question.
     *
     * @param capture the render being photographed
     * @return the capture with the after-sale name, or the original
     */
    private Capture saleShot(Capture capture) {
        if (saleBefore == null || !"payment".equals(capture.key())) {
            return capture;
        }
        return new Capture("finance_after_sale_"
                + (capture.dark() ? "dark" : "light") + "_w" + capture.width(),
                capture.key(), capture.dark(), capture.width());
    }

    /**
     * Sells one plan to the first ACTIVE customer, through the app's own sale path.
     *
     * @param plan the plan to sell
     * @throws Exception when the sale is refused
     */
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

    /**
     * The rail destination that owns a shell screen, so a shell capture reaches a page the way a
     * rail click does. Only the destinations the captures use are mapped; anything else fails
     * loudly instead of silently photographing the dashboard.
     *
     * @param screen the screen to reach
     * @return the rail button key
     */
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

    /**
     * The handoff a shell capture runs once its page controller exists: the same one the roster's
     * Open button performs, so the dossier is opened by production code, not by a test hook.
     *
     * @param target the screen being opened
     * @return the setup consumer, or null when the page needs none
     */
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

    /**
     * The id an act step names, without the leading "#" the scripts write it with. The lookup adds
     * its own "#", so an unstripped selector searched for "##navCustomers" and never matched.
     *
     * @param raw the selector as the script wrote it
     * @return the bare id
     */
    private static String selector(String raw) {
        return raw.trim().replaceFirst("^#", "");
    }

    /**
     * Runs {@code next} once the act script's thread has finished. The late still is written from
     * the FX thread, and the script needs that thread to deliver its clicks, so this polls instead
     * of joining. If the script is still running after {@link #ACTION_JOIN_MS}, the run fails
     * loudly rather than writing a frame taken before the script ended.
     *
     * @param waitedMs how long this wait has lasted so far
     * @param next what to run when the script is done or the wait has timed out
     */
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
        // Finished: give the last click or key one more beat to redraw before the frame.
        System.out.println("[ScreenShooter] act script finished after "
                + waitedMs + "ms of extra wait");
        actionWorker = null;
        PauseTransition redraw = new PauseTransition(Duration.millis(400));
        redraw.setOnFinished(e -> next.run());
        redraw.play();
    }

    /**
     * Runs the --act script on its own thread. The FX thread stays free to deliver the clicks and
     * keystrokes, which is what makes the second still show a real interaction: a robot click goes
     * through X11 hit testing, so a control that is covered, disabled or missing its handler still
     * photographs as unchanged.
     *
     * @param stage the capture stage
     */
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
                        // The same click, delivered to the control inside the process. A display
                        // that swallows synthetic pointer input leaves the first path unproven,
                        // and this one still shows the page's own answer to the gesture.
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
                        // A roster row, chosen by what it says rather than where it sits: the row
                        // whose first cell reads the given value, or row N with "#N" when the
                        // value is not unique. This is how a step reaches one record in a
                        // TableView that has no per-row node ids.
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

    /**
     * Selects one row of a TableView by its first cell, or by position when the value ends in
     * {@code #N}. Runs on the FX thread, because selection is a control operation.
     *
     * <p>The spec is {@code #tableId=value} or {@code #tableId=#N}. A value that matches no row,
     * or more than one, fails the step: a still of the wrong record photographs exactly like the
     * right one.
     *
     * @param stage the capture stage
     * @param spec the row specification from the act script
     */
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

    /**
     * Scrolls the nearest scroll pane above a control until the control sits inside the window, and
     * says whether it had to move anything. Runs on the FX thread.
     *
     * @param stage the capture stage
     * @param control the control about to be clicked
     * @return whether the page was scrolled
     */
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
        // The control's offset inside the scrollable content, then the value that puts it in the
        // middle of the viewport: the same move a person makes with the wheel.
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

    /**
     * Moves the real pointer over a node's centre and reports what the tooltip does there. A
     * disabled control takes no pointer events in JavaFX, so this prints the two halves of the
     * question separately: the tooltip attached to the control, and whether any popup window is
     * actually on screen. Only the second one can appear in a photograph.
     */
    private void hoverForRobot(Stage stage, javafx.scene.robot.Robot robot, String fxId)
            throws Exception {
        javafx.scene.Node control = awaitNode(stage, fxId, ACT_NODE_WAIT_MS);
        if (control == null) {
            throw new IllegalArgumentException("no node with fx:id " + fxId + " after waiting "
                    + (ACT_NODE_WAIT_MS / 1000) + "s");
        }
        // A layout that has not settled gives coordinates the control will not be at, and a move
        // to the wrong place is a hover that never happens: retry until the pointer reads back
        // inside the control's own box, and say each attempt so a miss is visible in the log.
        for (int attempt = 1; attempt <= 3; attempt++) {
            final int attemptNumber = attempt;
            java.util.concurrent.FutureTask<String> gesture =
                    new java.util.concurrent.FutureTask<>(() -> {
                        javafx.geometry.Bounds box =
                                control.localToScreen(control.getLayoutBounds());
                        if (box == null || box.getWidth() <= 0 || box.getHeight() <= 0) {
                            return "the control has no on-screen box to hover";
                        }
                        // The near edge, not the centre: a tooltip opens to the right of the
                        // pointer, so the left edge leaves the most room for it on the display.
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

    /** Prints every tooltip window JavaFX has on screen right now, if any. */
    private void reportTooltipPopups() {
        int popups = 0;
        for (javafx.stage.Window window : javafx.stage.Window.getWindows()) {
            // A Tooltip is itself a window (a PopupControl), not a node in the scene, so the
            // popup list is where a tooltip that is really showing turns up.
            if (window instanceof javafx.scene.control.Tooltip tooltip && window.isShowing()) {
                popups++;
                System.out.println("[ScreenShooter] tooltip popup showing: \""
                        + tooltip.getText() + "\"");
            }
        }
        System.out.println("[ScreenShooter] tooltip popups on screen: " + popups);
    }

    /** Builds the robot on the FX thread, where JavaFX expects it to be created. */
    private javafx.scene.robot.Robot robotOnFx() throws Exception {
        java.util.concurrent.FutureTask<javafx.scene.robot.Robot> task =
                new java.util.concurrent.FutureTask<>(javafx.scene.robot.Robot::new);
        javafx.application.Platform.runLater(task);
        return task.get(5, java.util.concurrent.TimeUnit.SECONDS);
    }

    /**
     * Clicks a node's centre with the real mouse, through X11 hit testing. The robot calls are
     * posted to the FX thread and this method's thread sleeps afterwards, so the FX thread is free
     * to deliver the click it just sent.
     */
    private void clickForRobot(Stage stage, javafx.scene.robot.Robot robot, String fxId,
                               boolean inProcess) throws Exception {
        javafx.scene.Node control = awaitNode(stage, fxId, ACT_NODE_WAIT_MS);
        if (control == null) {
            throw new IllegalArgumentException("no node with fx:id " + fxId + " after waiting "
                    + (ACT_NODE_WAIT_MS / 1000) + "s");
        }
        // A control below the fold has an on-screen box that is outside the window, so the pointer
        // is clamped to the window edge and never enters it. Bring it into the viewport first: the
        // click then lands where a person's would after they scrolled to the action.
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
            // A click whose target is outside the window cannot land, whatever the pointer does:
            // say so here instead of letting the gesture miss and the still look unchanged.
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
            // The pointer readback is the difference between "the click missed" and "the click
            // landed and the page ignored it": both photograph as an unchanged still.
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

    /**
     * What a click left behind, as the live scene sees it. Empty when the gesture reached the
     * control; otherwise the reason the still cannot be trusted, because a click that missed
     * photographs exactly like a fix that does nothing.
     *
     * @param control the control the script named
     * @param wasDisabled whether the control was already disabled before the gesture
     * @return the reason, or "" when the click reached it
     */
    private static String clickVerdict(javafx.scene.Node control, boolean wasDisabled,
                                       javafx.scene.Node focusAfter) {
        // No state check here: whether the page answered is what a step's own --expect-prop
        // asserts, and a momentary button has no toggle flag to change.
        if (control.getScene() == null || !control.isVisible()) {
            // The control left the page when the gesture landed (a back button that navigates
            // away is the plainest case). It cannot be hovered any more, and what it did is what
            // the step's own expectation asserts.
            return "";
        }
        if (!wasDisabled && control.isDisabled()) {
            // The control switched itself off in answer to the gesture. An unfreeze that leaves
            // its own button disabled is the page answering, and a disabled node cannot keep
            // focus or hover, so the checks below would call that a miss.
            return "";
        }
        if (control.isHover() || holdsFocus(control)) {
            return "";
        }
        if (focusAfter != null && holdsFocus(focusAfter)) {
            // The control handed the focus on deliberately (a button that opens a field and puts
            // the caret in it is the plainest case). Landing on that field is the page answering.
            return "";
        }
        return "the pointer is not over it and nothing took focus, so the click did not land";
    }

    /**
     * Prints what each --probe node is and what it holds, labelled before or after the act script.
     *
     * <p>The point is to separate three outcomes a still cannot: the gesture never landed, it
     * landed on a control that cannot take it (a label, a disabled field), or it landed and the
     * page answered with no visible change.
     *
     * @param stage the capture stage
     * @param phase "before" or "after"
     */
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

    /**
     * Reads each --expect-prop before the act script runs and fails the step when it already holds
     * the value the step is waiting for. A property that never moved cannot show that the gesture
     * changed anything: the shot is a still of the state it started in, and a "matched" line on it
     * reads as proof when it is the opposite.
     *
     * @param stage the capture stage
     */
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

    /**
     * Checks the property assertions the step declared for itself, after the act script has run.
     * Each entry is {@code #id.prop=value}; a mismatch is a failure, because that is the step
     * saying what the page should look like once the gesture has been delivered.
     *
     * @param stage the capture stage
     */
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
            // On the act worker the page may still be redrawing, so poll until the expected value
            // arrives or the window runs out, and say which of the two happened. On the capture
            // thread there is no interaction to wait for: one read is the whole truth.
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

    /** One property of a node, read on the FX thread. */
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

    /** The property itself, read on the FX thread by {@link #readProp}. */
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

    /** One of the carousel's own numbers, or why this node cannot give it. */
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

    /** One node's facts as a single line, read on the FX thread. */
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

    /**
     * Waits for a selector's node to appear, polling with the same lookup the assertions use.
     *
     * <p>The act script starts a fixed 300 ms after the capture begins, but the screen it is meant
     * to drive is attached later: the launch gate has to sign in, and the page then loads its data
     * on a background task. Looking the node up once, that early, is why every act step reported
     * "no node with fx:id" for ids that were plainly on screen in the still taken seconds later.
     *
     * @param stage the capture stage
     * @param fxId the id to wait for
     * @param timeoutMs how long to keep looking
     * @return the node, or null if it never appeared
     */
    private static javafx.scene.Node awaitNode(Stage stage, String rawId, long timeoutMs) {
        // The act scripts name their target the way the assertions do, with a leading "#"
        // (--act=click:#navCustomers). The lookup below adds its own "#", so an unstripped
        // selector searched for "##navCustomers" and never matched: every act step waited out the
        // full timeout for a node the probe had printed a line earlier, and no click ever landed.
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
                // A pending layout or a half-built page; keep looking until the deadline.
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

    /** The node a selector names: a scene lookup, with a walk of the tree behind it. */
    private static javafx.scene.Node nodeById(Stage stage, String fxId) {
        if (stage.getScene() == null) {
            return null;
        }
        javafx.scene.Node found = stage.getScene().lookup("#" + fxId);
        return found != null ? found : findById(stage.getScene().getRoot(), fxId);
    }

    /** Finds a node by id anywhere under the given root. */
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

    /**
     * The node a click should land on. A text field's clickable input is the inner field, not the
     * wrapper that also carries the label and the supporting row, so the gesture aims at the input
     * the way a user aiming at the box does.
     */
    private static javafx.scene.Node clickTarget(javafx.scene.Node node) {
        if (node instanceof io.m3fx.controls.textfield.M3TextField field) {
            return field.getInput();
        }
        return node;
    }

    /** Whether the scene's focus owner is the node or sits inside it. */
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

    /**
     * Delivers a mouse gesture to a node inside the process, through the control's own handlers.
     * Used by {@code press:} when the display swallows synthetic pointer input: it still exercises
     * the page's real click handling, it just does not prove the control is reachable on screen.
     *
     * @param node the node to click
     * @param screenX the point to click, in screen coordinates
     * @param screenY the point to click, in screen coordinates
     */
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

    /** One synthetic mouse event for {@link #dispatchClick}. */
    private static javafx.scene.input.MouseEvent mouse(
            javafx.event.EventType<javafx.scene.input.MouseEvent> type,
            javafx.geometry.Point2D local, double screenX, double screenY,
            javafx.scene.input.MouseButton button, boolean primaryDown,
            javafx.scene.input.PickResult pick) {
        return new javafx.scene.input.MouseEvent(type, local.getX(), local.getY(), screenX, screenY,
                button, 1, false, false, false, false, primaryDown, false, false, false, false,
                true, pick);
    }

    /**
     * Checks what the page must show and read once its interaction is done (--expect-after,
     * --expect-text). Runs on the FX thread, where the scene graph may be read.
     *
     * @param stage the capture stage
     */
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
            // The job passes every argument through one space-joined string, so a value with a
            // space in it arrives split; a plus stands in for the space inside a wanted text.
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

    /**
     * Checks that the still shows the thing it exists to prove, before it is written: a node that
     * must sit inside the visible viewport (--expect-on-screen), and a node count the page must
     * hold (--expect-count=scope:styleClass[:visible]=N). A capture that misses its subject fails
     * the run instead of passing quietly, which is the difference between a screenshot and a test.
     *
     * @param stage the capture stage
     */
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
            javafx.geometry.Bounds box = node.localToScene(node.getBoundsInLocal());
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
            // The gate's reason is a tooltip it shows from the parent's pointer events, because a
            // disabled control cannot show one itself: read it wherever the gate parked it rather
            // than only from Control.getTooltip, which is the arrangement that did not work.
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
                // The labels come from the bundle in the language the run is in, so the same line
                // proves the English and the Arabic still without a translation in the workflow.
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

    /** Whether a count satisfies the expected form: {@code N}, {@code >=N}, {@code >N}, {@code <=N} or {@code <N}. */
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

    /** How many descendants carry a style class, optionally counting only the visible ones. */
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

    /** Whether the scene shows a selector, on the FX thread. */
    private static boolean showsNow(Stage stage, String selector) {
        return stage.getScene() != null && stage.getScene().lookup(selector) != null;
    }

    /** The text a control holds, or null when the node has no text of its own. */
    private static String fieldText(javafx.scene.Node node) {
        // An M3Button is a PressableControl, not a Labeled, so a text dump that only looks for
        // Labeled nodes reads nothing on it and reports null for a control that names its action.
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

    /** Clicks a field, selects what is there and types the given text as real keystrokes. */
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
        // Focus the field that takes the keys, not the control that wraps it. An M3TextField keeps
        // its prompt over the inner TextField, so a synthetic click at the wrapper's centre can
        // land on the prompt and leave the field unfocused - the still then reads as a refusal the
        // app never made. Ask the input for focus first and keep the pointer click as a fallback.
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
                // Keystrokes without focus land nowhere, and the still then reads as a refusal.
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

    /**
     * The node that actually takes typed characters: an M3TextField's inner TextField, or the node
     * itself when it is already an input.
     *
     * @param node the control the act step names
     * @return the node to focus and read
     */
    private static javafx.scene.Node inputOf(javafx.scene.Node node) {
        if (node instanceof io.m3fx.controls.textfield.M3TextField field) {
            return field.getInput();
        }
        return node;
    }

    /** Presses one named key (--act=key:ENTER). */
    private void pressKey(javafx.scene.robot.Robot robot, String name) throws InterruptedException {
        javafx.scene.input.KeyCode code = javafx.scene.input.KeyCode.valueOf(
                name.toUpperCase(java.util.Locale.ROOT));
        javafx.application.Platform.runLater(() -> {
            robot.keyPress(code);
            robot.keyRelease(code);
        });
    }

    /** The key code that types one character of a scripted text. */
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

    /** Renders the scene root into a PNG via node snapshot (stage opacity does not affect it). */
    /**
     * The partial query a --payment-lookup or --attendance-lookup shot types: a name prefix for
     * "name", a phone prefix for "number", read from the seeded directory so the shot always has a
     * match to show.
     *
     * @param mode the flag's value: "name" or "number"
     * @return the partial query to type
     */
    /**
     * The query a --payment-pick shot types before it picks: the same name prefix for "name", and
     * for "number" a run of digits only one member's phone holds, so the phone pick lands on a
     * member of its own instead of on the first row of the whole directory, which is the member the
     * name path picks.
     *
     * @param mode the flag's value: "name" or "number"
     * @return the partial query to type
     */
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
            // Fall back to the list's own prefix; the shot still shows a pick, just not a new one.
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
                // A still has to show a list, not one row: take the first Latin fragment of a name
                // that at least two people match, so the panel has candidates under the field.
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

    /**
     * The last few list mutations the watch saw, printed when the FX thread throws. One mutation is
     * not enough: the change that breaks the pass can be the one before the last, because a skin
     * building its own children is a consequence of the node that appeared a moment earlier.
     */
    private static final java.util.ArrayDeque<String> RECENT_MUTATIONS = new java.util.ArrayDeque<>();

    /** Keeps the last few mutations, so the throw is printed beside its own history. */
    private static void recordMutation(String text) {
        synchronized (RECENT_MUTATIONS) {
            RECENT_MUTATIONS.addLast(text);
            while (RECENT_MUTATIONS.size() > 6) {
                RECENT_MUTATIONS.removeFirst();
            }
        }
    }

    /** Marks a node the watch has already covered, so a re-walk does not stack listeners. */
    private static final String WATCHED = "capture.mutation.watched";

    /**
     * Watches every list a CSS pass iterates — a node's style classes and a parent's children — and
     * prints the owner of the last change from the FX thread's uncaught handler. The crash this was
     * built for has no application frame, so the mutation is the only thing that names a node.
     *
     * @param scene the scene about to be photographed
     */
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

    /** Attaches the watch to one node and everything under it. Runs on the FX thread. */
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
                        // A node added during the run has to be covered too, or the next mutation
                        // on it is the one nobody records.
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

    /** A node as a person can find it: class, id and style classes. */
    private static String describeNode(javafx.scene.Node node) {
        StringBuilder text = new StringBuilder(node.getClass().getSimpleName())
                .append(node.getId() == null ? "" : "#" + node.getId())
                .append(node.getStyleClass());
        // The node's own id is often empty (a skin's scroll bar has none), so the chain above it
        // is what tells the reader which part of the page they are looking at.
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
            // The display, not the scene: a tooltip is a popup in its own window and no scene
            // snapshot can hold it. The grab is the stage's area plus a margin, so a popup that
            // opens beside the control is inside the frame.
            javafx.scene.robot.Robot robot = new javafx.scene.robot.Robot();
            // The whole display, not the window plus a margin: a popup opens beside its control and
            // a margin narrower than the popup cuts the sentence in half, which is how the first
            // two of these stills failed.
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
        // A scripted interaction that changed nothing on screen is the failure the byte sizes
        // caught last round: the still has to say so itself, or it reads as a fix that does nothing.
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

    /** The pixels of the before still, so the after still can be compared against it. */
    private int[] beforePixels;

    /**
     * Draws the run's failures onto the still itself. A click that never landed produces a picture
     * that looks exactly like a page refusing the interaction, and the band is what tells the two
     * apart for anyone reading the artifact instead of the log.
     *
     * @param image the still to stamp
     */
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
            // A red run is the point. A still taken after a click that never landed looks exactly
            // like a page that ignored the click, and only the exit code refuses that confusion.
            System.exit(1);
        }
        Platform.exit();
    }

    public static void main(String[] args) {
        // A capture is not a role test: the harness signs in as an admin unless the capture itself
        // says otherwise, so a screen that needs a role still renders.
        com.gym.ui.SessionContext.signedIn("capture", com.gym.model.StaffRole.ADMIN);
        launch(args);
    }
}
