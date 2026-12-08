package com.gym.controller;

import com.gym.GymApp;
import com.gym.ui.Data;
import com.gym.ui.I18n;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.effect.M3ParticleCanvas;
import io.m3fx.controls.glass.M3GlassPane;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.internal.MotionUtil;
import io.m3fx.controls.internal.SpringAnimation;
import io.m3fx.controls.progress.M3LinearProgress;
import io.m3fx.controls.textfield.M3TextField;
import io.m3fx.core.token.MotionTokens;
import javafx.animation.FadeTransition;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.fxml.FXML;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.util.Duration;

/**
 * The Apple-style launch experience for GYM-OS: splash screen → login gate → fluid morph into
 * the shell, plus the sign-out flow back to the gate.
 *
 * <p>The node tree lives in {@code /fxml/launch-gate.fxml} and opens in Scene Builder: loading it
 * injects every {@code @FXML} field below, and {@link #wireView()} connects what markup cannot
 * express — the leading icons, the prompt texts and Enter key on the fields' inner inputs, the
 * masked/plain password swap, the brand glyph's colour and scale, and the demo-credential flag. The overlay is not a
 * routed screen: {@link AppShellController} creates exactly one instance and delegates to it, and
 * the overlay is added as a child of the shell's scene root (the {@code app-shell-root} StackPane)
 * and removed again when the morph completes. The one brand node is declared once, in the splash,
 * and reparented into the card at the handoff, so the splash and the gate share one object.
 *
 * <p>Motion comes exclusively from the shared helpers ({@link MotionUtil#splashIn},
 * {@link MotionUtil#splashOut}, {@link MotionUtil#shake}, {@link MotionUtil#morphFromBounds},
 * {@link MotionUtil#enter}, {@link MotionUtil#exit}) plus tiny local beats built on
 * {@link SpringAnimation}. Everything runs on the FX thread; overlays are created, shown and
 * removed only there; a failed motion helper can never strand the user behind the gate (every
 * choreography step has a plain fade fallback).
 *
 * <p>Surfaces use the real liquid glass (Apple iOS 26 material, {@code io.m3fx.controls.glass}),
 * declared in the FXML: the splash brand panel is a CLEAR glass pane floating over an ambient
 * {@link M3ParticleCanvas} backdrop, and the login card is a REGULAR interactive glass pane (RECT,
 * 28px corners). Glass is reserved for these two floating chrome surfaces — the choreography
 * around them (splashOut dissolve, brand handoff, shell morph via
 * {@code MotionUtil.morphFromBounds}) is untouched, so a glass failure can no more strand the gate
 * than a motion failure could. Static styling for both layers lives in {@code theme/app.css}
 * ({@code .launch-*} classes); only values computed at runtime are set in code.
 */
public class LaunchGateController implements ScreenController {

    // ---- visual constants (colors always come from -md-sys-color-* looked-up colors) ----
    private static final double BRAND_GLYPH_SCALE = 44.0 / M3Icon.DEFAULT_SIZE;
    private static final double SPLASH_SCRIM_OPACITY = 0.97;
    private static final double SIGNOUT_SCRIM_OPACITY = 0.88;
    /** Half the brand badge's 96px box: the splash copy hangs this far below the window centre. */
    private static final double BRAND_MARK_HALF = 48;
    /** Breathing room between the badge and the splash headline. */
    private static final double SPLASH_COPY_GAP = 22;
    /**
     * How long the splash may hold the window before the gate is shown regardless. Comfortably
     * longer than the beats (1.4s) plus the dissolve (300ms), so it only ever fires when a beat
     * or a motion helper failed — and then the user still gets a login form.
     */
    private static final double SPLASH_DEADLINE_MILLIS = 2600;

    /** The shell that owns this gate; null only in the editor's no-arg construction. */
    private AppShellController shell;

    // ---- the view (from /fxml/launch-gate.fxml) ----
    @FXML private StackPane gateOverlay;      // full-window child of the shell's scene root
    @FXML private Region scrim;               // dimming backdrop (also the "veil" that hides boot)
    @FXML private StackPane splashLayer;      // splash content (brand + title + progress)
    @FXML private M3ParticleCanvas splashParticles; // ambient field; stopped once the splash hides
    @FXML private M3GlassPane splashGlassPanel; // CLEAR glass surface behind the splash brand
    @FXML private StackPane brandHolder;      // keeps the brand mark centered during the splash
    @FXML private StackPane brandMark;        // THE brand mark node — shared by splash and login card
    @FXML private M3Icon brandGlyph;          // the badge's stats glyph (recolored and scaled here)
    @FXML private VBox splashText;            // the part of the splash that dissolves via splashOut
    @FXML private M3LinearProgress splashProgress;
    @FXML private StackPane gateLayer;        // login gate content
    @FXML private M3GlassPane loginCard;
    @FXML private StackPane brandSlot;        // slot inside the login card the brand settles into
    @FXML private M3TextField usernameField;
    @FXML private M3TextField passwordField;
    @FXML private StackPane capsHint;
    @FXML private Label errorCaption;
    @FXML private M3Button signInButton;
    @FXML private M3LinearProgress signInBeat;
    @FXML private Label demoHint;             // seeded logins; renders only in a demo run

    // ---- runtime state (all FX-thread-only, guarded by gateShowing) ----
    private TextField passwordPlain;      // revealed (plain) input inside passwordField
    private PasswordField passwordMasked; // hidden (masked) input swapped in by default
    private M3IconButton passwordToggle;
    private FadeTransition overlayFade;   // local veil fade (not a MotionUtil transition)
    private boolean passwordHidden = true;
    private boolean syncingPassword;      // re-entrancy guard for the plain↔masked text sync
    private boolean signingIn;
    /** Bumped on every gate reset so a stale sign-in callback (gate re-opened mid-auth) is a no-op. */
    private int gateGeneration;
    /** True while any gate overlay is on the scene root — guards against stacking duplicates. */
    private boolean gateShowing;
    /** True once the splash has handed over to the gate, so no beat or deadline can repeat it. */
    private boolean splashHandedOff;
    /** The splash beat timeline, kept so a sign-out or a forced handoff can stop it. */
    private Timeline splashBeats;
    /** Fallback timer that shows the gate if the splash beats never reach their last keyframe. */
    private PauseTransition splashDeadline;

    /** The real password, kept in sync between the masked and the revealed input. */
    private final StringProperty realPassword = new SimpleStringProperty("");

    /**
     * Editor entry point: builds the view with no shell attached, which is what Scene Builder
     * needs because it instantiates the class named by {@code fx:controller} itself. The app
     * always uses the constructor below.
     */
    public LaunchGateController() {
        this(null);
    }

    /**
     * Creates the launch gate for the given shell. Called by {@link AppShellController} only.
     *
     * @param shell the shell controller used for prewarming, the morph target and page settling
     */
    public LaunchGateController(AppShellController shell) {
        this.shell = shell;
        gateOverlay = FxmlSupport.load(this, "launch-gate");
        wireView();
    }

    /** The overlay root the shell adds to its scene root, and removes when the morph completes. */
    @Override
    public Parent getRoot() {
        return gateOverlay;
    }

    /**
     * Connects behavior onto the nodes loaded from {@code launch-gate.fxml}. The prompt texts and
     * the Enter key live on the fields' inner inputs, which markup cannot reach; the password swap
     * is built here; and the demo hint follows the run's {@code gym.demoCredentials} flag rather
     * than the file, so a shipped build never prints working logins.
     */
    private void wireView() {
        scrim.setOpacity(SPLASH_SCRIM_OPACITY);

        usernameField.setLeadingIcon(M3Icon.symbol("person"));
        usernameField.getInput().setPromptText(I18n.tr("gate.field.usernamePrompt"));
        usernameField.getInput().textProperty().addListener((obs, ov, nv) -> clearError());
        usernameField.getInput().setOnAction(e -> attemptSignIn());
        passwordField.setLeadingIcon(M3Icon.symbol("lock"));

        buildPasswordInput();
        recolorBrandGlyph(brandGlyph, BRAND_GLYPH_SCALE);
        signInButton.setOnAction(e -> attemptSignIn());
        pinSplashCopyUnderTheBrand();

        demoHint.setVisible(GymApp.SHOW_DEMO_CREDENTIALS);
        demoHint.setManaged(GymApp.SHOW_DEMO_CREDENTIALS);
    }

    /**
     * Hangs the splash copy under the brand mark. The mark is centred in the window by the
     * splash layer, so the spacer above the headline is bound to half the window plus half the
     * badge plus the gap: the title starts just below the badge at any window size. The fixed
     * 92px the FXML carries only lines up on a 184px-tall window, which left the title, the
     * tagline, the progress line and the version stranded at the top of a maximised window while
     * the badge floated in the middle of an empty screen.
     */
    private void pinSplashCopyUnderTheBrand() {
        if (splashText == null || splashText.getChildren().isEmpty()
                || !(splashText.getChildren().get(0) instanceof Region lead)) {
            System.err.println("Launch gates: splash copy spacer not found — copy stays where it is.");
            return;
        }
        lead.prefHeightProperty().bind(Bindings.createDoubleBinding(
                () -> Math.max(0, splashLayer.getHeight() / 2 + BRAND_MARK_HALF + SPLASH_COPY_GAP),
                splashLayer.heightProperty()));
    }

    // =====================================================================================
    // Public entry points
    // =====================================================================================

    /**
     * Runs the full cold-start choreography: splash (fade/zoom in, brand + determinate progress
     * while the dashboard prewarms) → splashOut → login gate. Called by {@code GymApp.start}
     * when the shell was built for a launch that asked for the gates.
     */
    public void beginLaunchGates() {
        Platform.runLater(() -> {
            if (!ensureOverlayBuilt()) {
                return;
            }
            scrim.setOpacity(SPLASH_SCRIM_OPACITY);
            resetGateState();
            // Put the tree back into its splash state: the same view serves the sign-out flow,
            // which leaves the splash layer hidden and the brand mark inside the login card.
            splashHandedOff = false;
            stopSplashBeats();
            splashLayer.setVisible(true);
            splashParticles.setVisible(true);
            gateLayer.setVisible(false);
            loginCard.setVisible(true);
            brandMarkBackIntoTheSplash();
            gateShowing = true;
            MotionUtil.splashIn(gateOverlay);
            armSplashDeadline();
            Platform.runLater(this::playSplashBeats);
        });
    }

    /**
     * Shows the login gate over the running shell (sign-out flow and the command-palette
     * Authentication Vault action): quick dim of the shell, fresh fields, gate card enters.
     * The gate overlay is created once and reused — a second call never stacks a duplicate.
     */
    public void showLoginGate() {
        Platform.runLater(() -> {
            if (gateShowing) {
                return; // already on screen (splash or gate) — never stack overlays
            }
            if (!ensureOverlayBuilt()) {
                return;
            }
            // Whatever the splash was doing, it is over: a pending beat or deadline must not
            // hide the card or reparent the brand once the gate is on screen.
            splashHandedOff = true;
            stopSplashBeats();
            stopSplashDeadline();
            scrim.setOpacity(SIGNOUT_SCRIM_OPACITY);
            resetGateState();
            splashLayer.setVisible(false);
            splashParticles.setVisible(false);
            gateLayer.setVisible(true);
            loginCard.setVisible(true);
            gateShowing = true;

            // Quick fade/dim of the shell beneath, then the card rises in. Stop any veil
            // fade still in flight first (a very fast re-entry must never fight it).
            stopOverlayFade();
            gateOverlay.setOpacity(0);
            overlayFade = new FadeTransition(Duration.millis(220), gateOverlay);
            overlayFade.setToValue(1.0);
            overlayFade.setOnFinished(e -> overlayFade = null);
            overlayFade.play();

            MotionUtil.splashIn(loginCard);
            focusUsernameAfterLayout();
        });
    }

    /** @return true while a splash or login gate overlay is on the scene root */
    public boolean isGateShowing() {
        return gateShowing;
    }

    // =====================================================================================
    // Overlay attachment
    // =====================================================================================

    /**
     * Attaches the loaded overlay to the shell's scene root. Returns false (and disables the
     * gates) when no shell is attached or the scene is unavailable, so the app keeps working
     * normally in that case. Calling it while the overlay is already on screen is a no-op: the
     * tree is loaded once, and {@link #resetGateState()} clears it between shows.
     */
    private boolean ensureOverlayBuilt() {
        if (gateOverlay == null) {
            System.err.println("Launch gates: view missing — gates disabled.");
            return false;
        }
        if (gateOverlay.getParent() instanceof Pane) {
            return true; // already on the scene root (splash or gate showing)
        }
        if (shell == null) {
            System.err.println("Launch gates: no shell attached — gates disabled.");
            return false;
        }
        Region morphTarget = shell.getMorphTarget();
        Scene scene = morphTarget == null ? null : morphTarget.getScene();
        if (scene == null || !(scene.getRoot() instanceof Pane rootPane)) {
            System.err.println("Launch gates: scene root is not a Pane — gates disabled.");
            return false;
        }
        rootPane.getChildren().add(gateOverlay); // last child → paints above shell + palette
        return true;
    }

    /**
     * The password input: an {@link M3TextField} whose displayed input swaps between a
     * {@link PasswordField} (hidden, default) and the field's own plain {@link TextField}
     * (revealed). Both stay synced to {@link #realPassword}, so the floating label state of
     * the M3TextField keeps working in either mode. The M3TextField exposes its input row
     * publicly ({@code getInput().getParent()}), and no library file is modified.
     */
    private void buildPasswordInput() {
        passwordPlain = passwordField.getInput();
        passwordPlain.setPromptText(I18n.tr("gate.field.passwordPrompt"));
        passwordMasked = new PasswordField();
        passwordMasked.getStyleClass().addAll(passwordPlain.getStyleClass());
        passwordMasked.setPromptText(I18n.tr("gate.field.passwordPrompt"));
        // The masked input replaces the field's own input in the row, so it must participate
        // in the float state — otherwise the resting label overlays the typed mask dots.
        passwordField.trackAlternateInput(passwordMasked);

        // Plain (hidden) ↔ masked (shown): both mirror realPassword so either can be swapped
        // into view at any time without losing typed text.
        passwordPlain.textProperty().addListener((obs, ov, nv) -> {
            if (syncingPassword) {
                return;
            }
            syncingPassword = true;
            realPassword.set(nv);
            passwordMasked.setText(nv);
            syncingPassword = false;
        });
        passwordMasked.textProperty().addListener((obs, ov, nv) -> {
            if (syncingPassword) {
                return;
            }
            syncingPassword = true;
            realPassword.set(nv);
            passwordPlain.setText(nv);
            syncingPassword = false;
        });
        realPassword.addListener((obs, ov, nv) -> clearError());

        passwordField.setTrailingIcon(buildPasswordToggle());

        // Default state: masked input shown, plain input parked (still synced, never displayed).
        passwordHidden = true;
        if (passwordPlain.getParent() instanceof HBox row) {
            row.getChildren().set(row.getChildren().indexOf(passwordPlain), passwordMasked);
            HBox.setHgrow(passwordMasked, Priority.ALWAYS);
        } else {
            // Unexpected internal structure: stay functional with the plain field visible.
            System.err.println("Launch gates: password input row not found — reveal toggle disabled.");
            passwordToggle.setVisible(false);
        }

        // Caps Lock hint + Enter-to-sign-in on whichever input is currently on screen.
        passwordField.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.CAPS) {
                boolean show = !capsHint.isVisible();
                capsHint.setVisible(show);
                capsHint.setManaged(show);
            }
        });
        passwordPlain.focusedProperty().addListener((obs, ov, focused) -> hideCapsHintWhenUnfocused());
        passwordMasked.focusedProperty().addListener((obs, ov, focused) -> hideCapsHintWhenUnfocused());
        passwordPlain.setOnAction(e -> attemptSignIn());
        passwordMasked.setOnAction(e -> attemptSignIn());
    }

    private void hideCapsHintWhenUnfocused() {
        Platform.runLater(() -> {
            if (!passwordPlain.isFocused() && !passwordMasked.isFocused()
                    && (capsHint.isVisible() || capsHint.isManaged())) {
                capsHint.setVisible(false);
                capsHint.setManaged(false);
            }
        });
    }

    /** Show/hide (eye) toggle: swaps the masked and plain inputs and flips its own glyph. */
    private M3IconButton buildPasswordToggle() {
        passwordToggle = M3IconButton.standard(M3Icon.symbol("visibility"));
        passwordToggle.setAccessibleText(I18n.tr(passwordHidden
                ? "gate.a11y.showPassword" : "gate.a11y.hidePassword"));
        passwordToggle.setOnAction(e -> togglePasswordVisibility());
        return passwordToggle;
    }

    private void togglePasswordVisibility() {
        if (!(passwordPlain.getParent() instanceof HBox row)) {
            return;
        }
        Node visibleNow = passwordHidden ? passwordMasked : passwordPlain;
        Node visibleNext = passwordHidden ? passwordPlain : passwordMasked;
        int index = row.getChildren().indexOf(visibleNow);
        if (index < 0) {
            return;
        }
        row.getChildren().set(index, visibleNext);
        HBox.setHgrow(visibleNext, Priority.ALWAYS);
        passwordHidden = !passwordHidden;
        passwordToggle.setAccessibleText(I18n.tr(passwordHidden
                ? "gate.a11y.showPassword" : "gate.a11y.hidePassword"));
        passwordToggle.setGraphic(M3Icon.symbol(passwordHidden ? "visibility" : "visibility_off"));
        visibleNext.requestFocus();
        if (visibleNext instanceof TextField tf) {
            tf.positionCaret(tf.getText() == null ? 0 : tf.getText().length());
        }
    }

    /**
     * Forces the brand glyph to the primary-container foreground color and scales it up inside
     * its badge. The library CSS paints every icon {@code on-surface-variant} by default, and
     * CSS beats a programmatic fill — so the override goes on the SVGPath's inline style.
     * Defensive: if the internals ever change shape the default fill still renders.
     */
    private void recolorBrandGlyph(M3Icon glyph, double scale) {
        if (!glyph.getChildren().isEmpty() && glyph.getChildren().get(0) instanceof SVGPath svg) {
            svg.setStyle("-fx-fill: -md-sys-color-on-primary-container;");
            svg.setScaleX(scale);
            svg.setScaleY(scale);
        }
    }

    // =====================================================================================
    // Splash choreography
    // =====================================================================================

    /** Determinate 0→1 progress over ~1.4s while the dashboard prewarms between beats. */
    private void playSplashBeats() {
        if (splashHandedOff) {
            return;
        }
        if (gateOverlay == null || splashProgress == null || splashLayer == null) {
            // No progress line to drive: skip the beats rather than hold the veil for ever.
            finishSplash();
            return;
        }
        splashProgress.setProgress(0.04);
        Timeline beats = new Timeline(
                new KeyFrame(Duration.millis(260),
                        e -> prewarmDashboard(),
                        new KeyValue(splashProgress.progressProperty(), 0.34)),
                new KeyFrame(Duration.millis(700),
                        new KeyValue(splashProgress.progressProperty(), 0.62)),
                new KeyFrame(Duration.millis(1050),
                        new KeyValue(splashProgress.progressProperty(), 0.86)),
                new KeyFrame(Duration.millis(1400),
                        e -> finishSplash(),
                        new KeyValue(splashProgress.progressProperty(), 1.0)));
        beats.setOnFinished(e -> splashBeats = null);
        splashBeats = beats;
        beats.play();
    }

    /** Stops the splash beats, if they are still running. */
    private void stopSplashBeats() {
        Timeline beats = splashBeats;
        splashBeats = null;
        if (beats != null) {
            beats.stop();
        }
    }

    /**
     * Arms the splash's last resort: if the beats never reach their final keyframe (a beat threw,
     * a motion helper swallowed the dissolve's completion) the gate is still shown, so the
     * near-opaque scrim can never sit over the app with no way in.
     */
    private void armSplashDeadline() {
        stopSplashDeadline();
        PauseTransition deadline = new PauseTransition(Duration.millis(SPLASH_DEADLINE_MILLIS));
        deadline.setOnFinished(e -> {
            splashDeadline = null;
            if (!splashHandedOff && splashLayer != null && splashLayer.isVisible()) {
                System.err.println("Launch gates: splash did not finish — showing the gate directly.");
                handOffToGate();
            }
        });
        splashDeadline = deadline;
        deadline.play();
    }

    /** Stops the fallback timer, if it is still pending. */
    private void stopSplashDeadline() {
        PauseTransition deadline = splashDeadline;
        splashDeadline = null;
        if (deadline != null) {
            deadline.stop();
        }
    }

    /** Prewarms the shell's first screen so the post-morph shell paints instantly. */
    private void prewarmDashboard() {
        try {
            shell.loadScreen(Screen.DASHBOARD);
        } catch (Throwable t) {
            System.err.println("Launch gates: dashboard prewarm skipped (" + t + ")");
        }
    }

    /**
     * Splash → gate handoff. The text block dissolves via {@link MotionUtil#splashOut} while
     * the brand mark stays put; then the brand is reparented into the login card and springs
     * to its slot as the card blooms around it.
     */
    private void finishSplash() {
        if (splashHandedOff) {
            return;
        }
        if (gateOverlay == null || splashText == null) {
            handOffToGate();
            return;
        }
        MotionUtil.splashOut(splashText, this::handOffToGate);
    }

    /**
     * Splash → gate handoff, exactly once. The text block dissolves via
     * {@link MotionUtil#splashOut} first; this is the step that then hides the splash, moves the
     * brand mark into the card and blooms the card. It runs from the dissolve's completion, from
     * the deadline above, or straight away when the dissolve cannot run at all.
     */
    private void handOffToGate() {
        if (splashHandedOff) {
            return;
        }
        splashHandedOff = true;
        stopSplashBeats();
        stopSplashDeadline();
        // First statement: hide before splashOut's reset can repaint the dissolved text.
        splashLayer.setVisible(false);
        // The ambient particle field's timer gates on the node's own visible flag only,
        // so a canvas behind a hidden layer would keep burning CPU — stop it explicitly.
        splashParticles.setVisible(false);
        handBrandIntoCard();
        gateLayer.setVisible(true);
        loginCard.setVisible(true);
        MotionUtil.splashIn(loginCard);
        Platform.runLater(this::settleBrandIntoCard);
        focusUsernameAfterLayout();
    }

    /**
     * Returns the shared brand mark to the splash, for a second {@link #beginLaunchGates()} on the
     * same view (the handoff moves it into the login card and never moves it back).
     */
    private void brandMarkBackIntoTheSplash() {
        try {
            if (brandMark == null || brandHolder == null
                    || brandMark.getParent() == brandHolder) {
                return;
            }
            if (brandMark.getParent() instanceof Pane oldParent) {
                oldParent.getChildren().remove(brandMark);
            }
            brandMark.setTranslateX(0);
            brandMark.setTranslateY(0);
            brandHolder.getChildren().add(brandMark);
        } catch (Throwable t) {
            System.err.println("Launch gates: brand mark stayed in the card (" + t + ")");
        }
    }

    /** Scene position of the brand mark, captured just before the splash hands it to the card. */
    private double lastBrandSceneX;
    private double lastBrandSceneY;

    /** Moves the single brand mark node from the splash layer into the card's slot. */
    private void handBrandIntoCard() {
        try {
            if (brandMark != null && brandMark.getParent() != null) {
                Bounds inScene = brandMark.localToScene(brandMark.getBoundsInLocal());
                lastBrandSceneX = inScene.getMinX();
                lastBrandSceneY = inScene.getMinY();
                ((Pane) brandMark.getParent()).getChildren().remove(brandMark);
            }
            if (brandSlot != null && brandMark != null) {
                brandSlot.getChildren().add(brandMark);
            }
        } catch (Throwable t) {
            System.err.println("Launch gates: brand handoff skipped (" + t + ")");
        }
    }

    /**
     * Springs the brand mark from its old (splash) screen position to its rest position inside
     * the card: measure both scene positions, offset by the delta, then let the spring drive
     * the translate back to 0. Transform-only, so it never disturbs the card's layout.
     */
    private void settleBrandIntoCard() {
        try {
            if (brandMark == null || brandMark.getScene() == null) {
                return;
            }
            // The gate layer only became visible this pulse — the queued runnable can run
            // BEFORE the card's first real layout pass, so force one (idempotent when clean).
            if (brandMark.getScene().getRoot() instanceof Pane rootPane) {
                rootPane.applyCss();
                rootPane.layout();
            }
            Bounds now = brandMark.localToScene(brandMark.getBoundsInLocal());
            brandMark.setTranslateX(lastBrandSceneX - now.getMinX());
            brandMark.setTranslateY(lastBrandSceneY - now.getMinY());
            SpringAnimation.animate(brandMark.translateXProperty(), 0,
                    MotionTokens.chromeSettle(), null);
            SpringAnimation.animate(brandMark.translateYProperty(), 0,
                    MotionTokens.chromeSettle(), null);
        } catch (Throwable t) {
            System.err.println("Launch gates: brand settle skipped (" + t + ")");
        }
    }

    private void focusUsernameAfterLayout() {
        Platform.runLater(() -> {
            if (usernameField != null && usernameField.getScene() != null) {
                usernameField.getInput().requestFocus();
            }
        });
    }

    // =====================================================================================
    // Validation + sign-in
    // =====================================================================================

    private void resetGateState() {
        gateGeneration++;
        if (usernameField != null) {
            usernameField.getInput().setText("");
            usernameField.setError(false);
        }
        syncingPassword = true;
        realPassword.set("");
        if (passwordPlain != null) {
            passwordPlain.setText("");
        }
        if (passwordMasked != null) {
            passwordMasked.setText("");
        }
        syncingPassword = false;
        if (passwordField != null) {
            passwordField.setError(false);
        }
        if (passwordHidden == false) {
            togglePasswordVisibility(); // always come back masked
        }
        clearError();
        signingIn = false;
        if (signInButton != null) {
            signInButton.setDisable(false);
            signInButton.setText(I18n.tr("gate.action.signin"));
        }
        if (signInBeat != null) {
            signInBeat.setVisible(false);
            signInBeat.setManaged(false);
            signInBeat.setProgress(0);
        }
    }

    private void clearError() {
        if (errorCaption != null) {
            errorCaption.setVisible(false);
            errorCaption.setManaged(false);
        }
        if (usernameField != null) {
            usernameField.setError(false);
        }
        if (passwordField != null) {
            passwordField.setError(false);
        }
    }

    /** Apple-style inline failure: spring shake of the card + an error caption. No dialogs. */
    private void showValidationError(String message, M3TextField offendingField) {
        errorCaption.setText(message);
        errorCaption.setVisible(true);
        errorCaption.setManaged(true);
        if (offendingField != null) {
            offendingField.setError(true);
        }
        MotionUtil.slideIn(errorCaption, 6, 120);
        MotionUtil.shake(loginCard);
    }

    /**
     * Real sign-in (rule 16): light client-side checks for instant feedback, then the actual
     * credential check runs off the FX thread via {@link Data#submit} →
     * {@link Data#authenticate}. Success completes the morph and publishes the signed-in
     * identity to the shell; every failure shakes the card with short sentence-case copy
     * (wrong credentials highlight the password field, an inactive account blames nobody).
     */
    private void attemptSignIn() {
        if (gateOverlay == null || signingIn || loginCard == null || !loginCard.isVisible()) {
            return;
        }
        String username = usernameField.getInput().getText() == null
                ? "" : usernameField.getInput().getText().trim();
        String password = realPassword.get() == null ? "" : realPassword.get();
        clearError();

        if (username.isEmpty()) {
            showValidationError(I18n.tr("gate.error.usernameRequired"), usernameField);
            usernameField.getInput().requestFocus();
            return;
        }
        if (password.isEmpty()) {
            showValidationError(I18n.tr("gate.error.passwordRequired"), passwordField);
            return;
        }

        // "Signing in…" beat: button disabled, thin progress line as motion feedback while the
        // real authentication runs on a background task (it may also bootstrap the database on
        // the very first run, which takes a moment). The outcome comes from the callbacks.
        signingIn = true;
        signInButton.setDisable(true);
        signInButton.setText(I18n.tr("gate.action.signingIn"));
        signInBeat.setVisible(true);
        signInBeat.setManaged(true);
        signInBeat.setProgress(0);
        Timeline beat = new Timeline(
                new KeyFrame(Duration.millis(700),
                        new KeyValue(signInBeat.progressProperty(), 1.0)));
        beat.play();

        final int generation = gateGeneration;
        Data.submit(
                () -> Data.authenticate(username, password),
                result -> {
                    if (generation != gateGeneration || gateOverlay == null) {
                        return; // gate was reset or removed while the check ran
                    }
                    // The callbacks are the end of the line: an exception thrown here would leave
                    // the button disabled on "Signing in…" with no way forward, so the gate puts
                    // itself back into its editable state instead.
                    try {
                        if (result.kind() == Data.AuthResult.Status.OK) {
                            shell.setSignedInUser(result.fullName(), result.role());
                            completeSignIn();
                            return;
                        }
                        signInFailure(result.error(),
                                result.kind() == Data.AuthResult.Status.INVALID_CREDENTIALS
                                        ? passwordField : null);
                    } catch (Throwable t) {
                        System.err.println("Launch gates: sign-in handoff failed (" + t + ")");
                        signInFailure(I18n.tr("gate.error.unavailable"), null);
                    }
                },
                error -> {
                    if (generation != gateGeneration || gateOverlay == null) {
                        return;
                    }
                    try {
                        signInFailure(I18n.tr("gate.error.unavailable"), null);
                    } catch (Throwable t) {
                        System.err.println("Launch gates: sign-in failure copy failed (" + t + ")");
                    }
                });
    }

    /** Rolls the gate back to its editable state and surfaces the failure copy. */
    private void signInFailure(String message, M3TextField offendingField) {
        signingIn = false;
        signInButton.setDisable(false);
        signInButton.setText(I18n.tr("gate.action.signin"));
        signInBeat.setVisible(false);
        signInBeat.setManaged(false);
        signInBeat.setProgress(0);
        showValidationError(message, offendingField);
    }

    // =====================================================================================
    // Success morph: card → whole app
    // =====================================================================================

    /**
     * The showpiece. Captures the login card's scene bounds, lets the shell morph out of that
     * footprint ({@link MotionUtil#morphFromBounds}, transform-only) while the gate veil lifts,
     * then removes the overlay entirely. Any failure falls back to a plain fade so the user is
     * never stranded behind the gate.
     */
    private void completeSignIn() {
        if (gateOverlay == null || loginCard == null) {
            return;
        }
        try {
            Bounds cardBounds = loginCard.localToScene(loginCard.getBoundsInLocal());
            Region morphTarget = shell.getMorphTarget();
            if (morphTarget == null || morphTarget.getScene() == null
                    || cardBounds.getWidth() <= 0 || cardBounds.getHeight() <= 0) {
                throw new IllegalStateException("morph target or card bounds unavailable");
            }
            loginCard.setVisible(false); // the shell now "is" the card expanding
            MotionUtil.morphFromBounds(morphTarget, cardBounds, true, this::afterMorph);
            liftVeil();
        } catch (Throwable t) {
            System.err.println("Launch gates: morph unavailable, using fade (" + t + ")");
            MotionUtil.exit(gateOverlay, this::removeOverlay);
        }
    }

    /** Fades the gate scrim away while the shell is morphing beneath it. */
    private void liftVeil() {
        if (gateOverlay == null) {
            return;
        }
        stopOverlayFade();
        overlayFade = new FadeTransition(Duration.millis(260), gateOverlay);
        overlayFade.setToValue(0.0);
        overlayFade.setOnFinished(e -> {
            overlayFade = null;
            removeOverlay();
        });
        overlayFade.play();
    }

    /** Stops the in-flight veil fade (if any) so a new one always starts from a clean state. */
    private void stopOverlayFade() {
        FadeTransition fade = overlayFade;
        overlayFade = null;
        if (fade != null) {
            fade.stop();
        }
    }

    /** Runs when the shell has fully expanded: clean up, settle, done. */
    private void afterMorph() {
        removeOverlay();
        try {
            Region morphTarget = shell.getMorphTarget();
            if (morphTarget != null) {
                MotionUtil.cancelNodeMotion(morphTarget); // defensive identity
            }
            shell.settleCurrentPage(); // re-enters via MotionUtil.enter(page, UP, 1.0) if needed
        } catch (Throwable t) {
            System.err.println("Launch gates: post-morph settle skipped (" + t + ")");
        }
    }

    /**
     * Removes the overlay from the scene root. The view itself is kept: the same tree serves the
     * sign-out flow, and {@link #resetGateState()} puts its fields back to their resting state.
     */
    private void removeOverlay() {
        stopOverlayFade();
        if (gateOverlay != null && gateOverlay.getParent() instanceof Pane parent) {
            parent.getChildren().remove(gateOverlay);
        }
        gateShowing = false;
        signingIn = false;
        // The morph's own completion can be skipped (its onDone is not invoked when the node
        // leaves the scene mid-flight), so the page settle cannot depend on it: a page left
        // mid-entrance would sit half-faded behind an empty shell with no way to recover.
        if (shell != null) {
            try {
                shell.settleCurrentPage();
            } catch (Throwable t) {
                System.err.println("Launch gates: page settle skipped (" + t + ")");
            }
        }
    }
}
