package com.gym.controller;

import com.gym.GymApp;
import com.gym.ui.Data;
import com.gym.ui.I18n;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.internal.MotionUtil;
import io.m3fx.controls.progress.M3LinearProgress;
import io.m3fx.controls.textfield.M3TextField;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.fxml.FXML;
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
import javafx.util.Duration;

/**
 * The sign-in page for GYM-OS: one static card over a plain scrim, shown at startup and again on
 * sign-out.
 *
 * <p>There is no splash and no launch choreography any more. The animated launch (particle field,
 * glass panels, splash beats, brand handoff and the shell morph) was the slowest thing in the app,
 * so it was removed on request: the card appears as it is, and the shell behind the scrim is
 * revealed the moment the credential check passes. What the screen still does is the sign-in
 * itself, unchanged: the real credential check runs through {@link Data#authenticate} on a
 * background task and the outcome is the same copy as before.
 *
 * <p>The node tree lives in {@code /fxml/launch-gate.fxml} and opens in Scene Builder: loading it
 * injects every {@code @FXML} field below, and {@link #wireView()} connects what markup cannot
 * express — the leading icons, the prompt texts and Enter key on the fields' inner inputs, the
 * masked/plain password swap and the demo-credential flag. The overlay is not a routed screen:
 * {@link AppShellController} creates exactly one instance and delegates to it, and the overlay is
 * added as a child of the shell's scene root (the {@code app-shell-root} StackPane) and removed
 * again on a successful sign-in.
 *
 * <p>Static styling lives in {@code theme/app.css} ({@code .launch-*} classes); only values
 * computed at runtime are set in code.
 */
public class LaunchGateController implements ScreenController {

    // ---- visual constants (colors always come from -md-sys-color-* looked-up colors) ----


    /** The shell that owns this gate; null only in the editor's no-arg construction. */
    private AppShellController shell;

    // ---- the view (from /fxml/launch-gate.fxml) ----
    @FXML private StackPane gateOverlay;      // full-window child of the shell's scene root
    @FXML private Region scrim;               // plain backdrop behind the card
    @FXML private StackPane gateLayer;        // the sign-in card's layer
    @FXML private M3Card loginCard;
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
    private boolean passwordHidden = true;
    private boolean syncingPassword;      // re-entrancy guard for the plain↔masked text sync
    private boolean signingIn;
    /** Bumped on every gate reset so a stale sign-in callback (gate re-opened mid-auth) is a no-op. */
    private int gateGeneration;
    /** True while the gate overlay is on the scene root — guards against stacking duplicates. */
    private boolean gateShowing;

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
     * @param shell the shell controller used for prewarming, the scene lookup and page settling
     */
    public LaunchGateController(AppShellController shell) {
        this.shell = shell;
        gateOverlay = FxmlSupport.load(this, "launch-gate");
        wireView();
    }

    /** The overlay root the shell adds to its scene root, and removes on a successful sign-in. */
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
        usernameField.setLeadingIcon(M3Icon.symbol("person"));
        usernameField.getInput().setPromptText(I18n.tr("gate.field.usernamePrompt"));
        usernameField.getInput().textProperty().addListener((obs, ov, nv) -> clearError());
        usernameField.getInput().setOnAction(e -> attemptSignIn());
        passwordField.setLeadingIcon(M3Icon.symbol("lock"));

        buildPasswordInput();
        signInButton.setOnAction(e -> attemptSignIn());

        demoHint.setVisible(GymApp.SHOW_DEMO_CREDENTIALS);
        demoHint.setManaged(GymApp.SHOW_DEMO_CREDENTIALS);
    }

    // =====================================================================================
    // Public entry points
    // =====================================================================================

    /**
     * Shows the sign-in page at startup. Called by {@code GymApp.start} for a launch that asks for
     * the gates. The page is static, so this is one overlay attach plus a prewarm of the dashboard
     * behind it; there is no splash to run and nothing to wait for.
     */
    public void beginLaunchGates() {
        Platform.runLater(() -> {
            if (!ensureOverlayBuilt()) {
                return;
            }
            resetGateState();
            gateLayer.setVisible(true);
            loginCard.setVisible(true);
            gateShowing = true;
            // The dashboard loads behind the card, so the shell paints at once after sign-in.
            prewarmDashboard();
            focusUsernameAfterLayout();
        });
    }

    /**
     * Shows the sign-in page over the running shell (the sign-out flow and the command palette's
     * Authentication Vault action): fresh fields, the same static card, no animation. The overlay
     * is created once and reused — a second call never stacks a duplicate.
     */
    public void showLoginGate() {
        Platform.runLater(() -> {
            if (gateShowing) {
                return; // already on screen — never stack overlays
            }
            if (!ensureOverlayBuilt()) {
                return;
            }
            resetGateState();
            gateLayer.setVisible(true);
            loginCard.setVisible(true);
            gateShowing = true;
            focusUsernameAfterLayout();
        });
    }

    /** @return true while the sign-in overlay is on the scene root */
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
            return true; // already on the scene root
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
        // The row is found through whichever input is on screen. Asking the plain input for its
        // parent returned null while the masked input held the row, so the eye was drawn but dead.
        Node visibleNow = passwordHidden ? passwordMasked : passwordPlain;
        Node visibleNext = passwordHidden ? passwordPlain : passwordMasked;
        if (!(visibleNow.getParent() instanceof HBox row)) {
            return;
        }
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

    /** Prewarms the shell's first screen so the post-morph shell paints instantly. */
    private void prewarmDashboard() {
        try {
            shell.loadScreen(Screen.DASHBOARD);
        } catch (Throwable t) {
            System.err.println("Launch gates: dashboard prewarm skipped (" + t + ")");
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
     * {@link Data#authenticate}. Success removes the sign-in page and hands the window to the
     * shell; every failure shakes the card with short sentence-case copy (wrong credentials
     * highlight the password field, an inactive account blames nobody).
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
                            shell.setSignedInUser(result.administratorId(), result.fullName(),
                                    result.role());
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
    // Success: the sign-in page goes away
    // =====================================================================================

    /**
     * A successful sign-in removes the overlay and hands the window to the shell. No morph, no
     * veil: the sign-in page is static, so it simply goes away — the shell behind it was laid out
     * already (the dashboard is prewarmed when the page is first shown).
     */
    private void completeSignIn() {
        removeOverlay();
    }

    /**
     * Removes the overlay from the scene root. The view itself is kept: the same tree serves the
     * sign-out flow, and {@link #resetGateState()} puts its fields back to their resting state.
     */
    private void removeOverlay() {
        if (gateOverlay != null && gateOverlay.getParent() instanceof Pane parent) {
            parent.getChildren().remove(gateOverlay);
        }
        gateShowing = false;
        signingIn = false;
        // A page can be entered while the page is up: settle it, so the shell never sits
        // half-faded with no way to recover.
        if (shell != null) {
            try {
                shell.settleCurrentPage();
            } catch (Throwable t) {
                System.err.println("Launch gates: page settle skipped (" + t + ")");
            }
        }
    }
}
