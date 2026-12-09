package com.gym.controller;

import com.gym.ui.Data;
import com.gym.ui.I18n;
import io.m3fx.controls.button.ButtonVariant;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.progress.M3CircularProgress;
import io.m3fx.controls.selection.M3CheckBox;
import io.m3fx.controls.textfield.M3TextField;
import java.util.Locale;
import java.util.prefs.Preferences;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.NodeOrientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * Controller for the in-gallery Authentication &amp; Security Portal — the
 * "Authentication Vault" screen the shell loads on the sign-out path when the Apple-style
 * launch gates are disabled (tests, standalone previews) or when it is picked from the command
 * palette. {@link LaunchGateController} owns the splash → login → morph choreography; this
 * screen is the same sign-in in place. The identifier and password go to the real credential
 * check ({@link com.gym.ui.Data#authenticate} → {@code AdministratorDao} + {@code Passwords},
 * rule 16): a successful sign-in publishes the account's name and role to the shell chrome and
 * opens the dashboard, and each failure (wrong credentials, inactive account, database down)
 * answers with its own copy. No client-side password rule stands in for the database check.
 *
 * <p>The node tree lives in {@code /fxml/login.fxml} (openable in Scene Builder): the
 * constructor loads it through {@link FxmlSupport}, which injects every {@code @FXML} field
 * below, and then wires the behavior markup cannot express (the masked-password swap, the eye
 * toggle, the caps-lock hint, the failed-attempt lockout and the feedback overlay).
 *
 * <p>The page is one static card: the animated 3D hero, the particle backdrop, the glass canopy
 * and the brand block that used to sit beside it were removed on request (they made the sign-in
 * page the heaviest screen in the app), so what is left is the form and its feedback.
 */
public class LoginController implements ScreenController {

    /** Consecutive refused sign-ins before the form closes for a cooldown. */
    private static final int LOCKOUT_THRESHOLD = 5;
    /** First cooldown in seconds; each further lockout doubles it up to {@link #LOCKOUT_MAX_SECONDS}. */
    private static final int LOCKOUT_FIRST_SECONDS = 60;
    /** Ceiling for the doubling cooldown, so a long shift is never locked out for good. */
    private static final int LOCKOUT_MAX_SECONDS = 300;
    /** Preference node/keys for the remembered staff identifier. */
    private static final String PREF_REMEMBER = "rememberIdentifier";
    private static final String PREF_IDENTIFIER = "rememberedIdentifier";

    // ---- View fields, injected by FxmlSupport from /fxml/login.fxml ----
    @FXML private StackPane rootPane;
    @FXML private HBox mainHBox;
    @FXML private StackPane cardGlow;
    @FXML private M3Card authCard;
    @FXML private StackPane feedbackContainer;
    @FXML private HBox feedbackBox;
    @FXML private M3Icon feedbackIcon;
    @FXML private Label feedbackLabel;
    @FXML private M3TextField usernameField;
    @FXML private Label usernameHelper;
    /** The password field and its eye toggle, as one row that follows the reading direction. */
    @FXML private HBox passwordRow;
    /** Password input: M3 wrapper whose inner input swaps masked (PasswordField) ↔ plain. */
    @FXML private M3TextField passwordField;
    private PasswordField passwordMasked;
    @FXML private M3IconButton passwordToggleBtn;
    @FXML private Label capsLockAlert;
    @FXML private M3CheckBox rememberMeCheckBox;
    @FXML private HBox rememberRow;
    @FXML private M3Button loginButton;
    @FXML private M3Icon loginArrow;
    @FXML private M3CircularProgress loginSpinner;
    @FXML private M3Button forgotPasswordButton;
    /** Cooldown row: radial countdown plus its copy, hidden until the lockout starts. */
    @FXML private HBox lockoutRow;
    @FXML private M3CircularProgress lockoutRing;
    @FXML private Label lockoutLabel;

    /** Hosts this screen's dialog (and the standalone-preview status message) on the scene root. */
    private final M3Overlay feedback = new M3Overlay();

    /** Whether the plain input is currently on screen (masked PasswordField by default). */
    private boolean passwordRevealed;
    /** One credential check at a time: the button is disabled while the database answers. */
    private boolean signingIn;
    /** Re-entrancy guard for the masked ↔ revealed text sync. */
    private boolean syncingPasswordText;
    /** Re-entrancy guard while the remembered identifier is restored into the field. */
    private boolean restoringRemembered;
    /** Consecutive refused sign-ins since the last success or lockout. */
    private int failedAttempts;
    /** How many lockouts have happened, so the next cooldown can be longer. */
    private int lockoutCount;
    /** Seconds left in the running cooldown. */
    private int lockoutSeconds;
    /** Length of the running cooldown, used for the ring's fraction. */
    private int lockoutTotalSeconds;
    /** True while the form is closed for a cooldown. */
    private boolean lockedOut;
    /** One-second ticker for the cooldown; null when no lockout is running. */
    private Timeline lockoutTicker;

    /**
     * Loads the Authentication Vault view, then wires the behavior FXML cannot express. The
     * loaded tree exists and every {@code @FXML} field is assigned before any of it runs.
     */
    public LoginController() {
        rootPane = FxmlSupport.load(this, "login");
        buildMaskedInput();
        // The eye sits inside the field at its trailing edge, not beside it in the row: the field
        // lays its trailing icon out in its own 56dp box, so the icon is in the field's border and
        // the typed text stops at its hit target instead of running under it.
        passwordRow.getChildren().remove(passwordToggleBtn);
        passwordField.setTrailingIcon(passwordToggleBtn);
        passwordToggleBtn.setOnAction(e -> onTogglePasswordVisibility());
        loginButton.setOnAction(e -> onLogin());
        forgotPasswordButton.setOnAction(e -> onForgotPassword());

        installFeedbackLayer(rootPane);
        installCapsLockWatch();
        applyTextDirection();
        restoreRememberedIdentifier();
        rememberMeCheckBox.selectedProperty()
                .addListener((obs, wasSelected, selected) -> onRememberMeChanged(selected));

        passwordToggleBtn.setGraphic(M3Icon.symbol("visibility"));
        passwordToggleBtn.setAccessibleText(I18n.tr("login.a11y.showPassword"));
        // Editing again clears the inline tray and the field error.
        usernameField.textProperty().addListener((obs, ov, nv) -> clearErrors());
        passwordField.getInput().textProperty().addListener((obs, ov, nv) -> clearErrors());
    }

    @Override
    public Parent getRoot() {
        return rootPane;
    }

    /** Test and diagnostic access: the identifier field, read-only use. */
    M3TextField getUsernameField() {
        return usernameField;
    }

    /** Test and diagnostic access: the password wrapper, read-only use. */
    M3TextField getPasswordField() {
        return passwordField;
    }

    /** True while a credential check is in flight (the button is disabled then). */
    boolean isSigningIn() {
        return signingIn;
    }

    /** True while the form is closed for a cooldown after repeated refused sign-ins. */
    boolean isLockedOut() {
        return lockedOut;
    }

    /**
     * Real sign-in (rule 16). Only empty fields are refused here, because the password rule
     * lives in the account row, not in the screen. The credential check runs off the FX thread
     * through {@link com.gym.ui.Data#submit} → {@link com.gym.ui.Data#authenticate}: success
     * publishes the signed-in identity to the shell and opens the dashboard, and each failure
     * kind answers with its own copy in the card's inline tray — wrong credentials highlight the
     * identifier, an inactive account blames nobody, a database failure says sign-in is
     * unavailable. Five refused sign-ins in a row close the form for a counted cooldown.
     */
    public void onLogin() {
        if (signingIn || lockedOut) {
            return;
        }
        String identifier = usernameField.getText() == null ? "" : usernameField.getText().trim();
        String password = passwordField.getInput().getText() == null
                ? "" : passwordField.getInput().getText();
        clearErrors();

        boolean identifierOk = !identifier.isEmpty();
        usernameField.setError(!identifierOk);
        if (!identifierOk) {
            usernameField.setSupportingText(I18n.tr("login.error.staffIdRequired"));
        }
        boolean passwordOk = !password.isEmpty();
        if (!passwordOk) {
            showFeedback(I18n.tr("login.error.passwordRequired"));
        }
        if (!identifierOk || !passwordOk) {
            return;
        }

        setBusy(true);
        Data.submit(
                () -> Data.authenticate(identifier, password),
                result -> {
                    setBusy(false);
                    if (result.kind() == Data.AuthResult.Status.OK) {
                        failedAttempts = 0;
                        lockoutCount = 0;
                        if (rememberMeCheckBox.isSelected()) {
                            storeRememberedIdentifier(identifier);
                        }
                        publishSignedIn(result.fullName(), result.role());
                        navigateToDashboard();
                        return;
                    }
                    if (result.kind() == Data.AuthResult.Status.INACTIVE) {
                        // Not a brute-force attempt: the account is closed, the password is right.
                        showFeedback(I18n.tr("login.error.inactive"));
                        return;
                    }
                    registerFailedAttempt();
                    if (lockedOut) {
                        return;
                    }
                    usernameField.setError(true);
                    showFeedback(I18n.tr("login.error.invalid"));
                },
                error -> {
                    setBusy(false);
                    showFeedback(I18n.tr("login.error.unavailable"));
                });
    }

    /** Busy beat: one check at a time, the button says what is happening, the spinner turns. */
    private void setBusy(boolean busy) {
        signingIn = busy;
        loginButton.setDisable(busy);
        loginButton.setText(I18n.tr(busy ? "login.action.verifying" : "login.action.submit"));
        loginSpinner.setVisible(busy);
        loginSpinner.setManaged(busy);
        if (busy) {
            setCapsLockAlert(false);
        }
    }

    // ------------------------------------------------------------------
    // Repeated-failure cooldown
    // ------------------------------------------------------------------

    /** Counts a refused credential check and closes the form once the threshold is reached. */
    private void registerFailedAttempt() {
        failedAttempts++;
        if (failedAttempts >= LOCKOUT_THRESHOLD) {
            startLockout();
        }
    }

    /**
     * Closes the form for a counted cooldown. The first is {@link #LOCKOUT_FIRST_SECONDS} and
     * each further one doubles, capped at {@link #LOCKOUT_MAX_SECONDS}, so an operator who keeps
     * trying waits longer without ever being shut out of their own shift.
     */
    private void startLockout() {
        failedAttempts = 0;
        lockoutTotalSeconds = Math.min(
                LOCKOUT_FIRST_SECONDS << Math.min(lockoutCount, 8), LOCKOUT_MAX_SECONDS);
        lockoutCount++;
        lockoutSeconds = lockoutTotalSeconds;
        clearErrors();
        setLockedOut(true);
        showLockoutCopy();
        lockoutTicker = new Timeline(new KeyFrame(Duration.seconds(1), tick -> tickLockout()));
        lockoutTicker.setCycleCount(Animation.INDEFINITE);
        lockoutTicker.play();
    }

    /** One second of the cooldown: the copy and the ring both count down, then the form reopens. */
    private void tickLockout() {
        lockoutSeconds--;
        if (lockoutSeconds <= 0) {
            endLockout();
            return;
        }
        showLockoutCopy();
    }

    /** The countdown copy and the radial ring's fraction, both derived from the same second. */
    private void showLockoutCopy() {
        lockoutLabel.setText(I18n.tr("login.lockout.countdown", lockoutSeconds));
        lockoutRing.setProgress(lockoutTotalSeconds == 0
                ? 0 : (double) lockoutSeconds / lockoutTotalSeconds);
    }

    /** Closes or reopens the whole form, and points the operator at the administrator link. */
    private void setLockedOut(boolean locked) {
        lockedOut = locked;
        usernameField.setDisable(locked);
        passwordField.setDisable(locked);
        rememberMeCheckBox.setDisable(locked);
        loginButton.setDisable(locked);
        // While the form is closed the reset link is the only way forward, so it is emphasized.
        forgotPasswordButton.setVariant(locked ? ButtonVariant.TONAL : ButtonVariant.TEXT);
        lockoutRow.setVisible(locked);
        lockoutRow.setManaged(locked);
    }

    /** Stops the ticker and hands the form back to the operator. */
    private void endLockout() {
        if (lockoutTicker != null) {
            lockoutTicker.stop();
            lockoutTicker = null;
        }
        lockoutSeconds = 0;
        lockoutRing.setProgress(0);
        setLockedOut(false);
    }

    // ------------------------------------------------------------------
    // Caps Lock hint
    // ------------------------------------------------------------------

    /**
     * Flags Caps Lock from the keys the operator actually types. The platform locking-state
     * query the screen's spec suggests is not usable here: it throws in headless CI and is
     * unsupported on macOS, and it would pull {@code java.desktop} onto the app's path. A
     * letter key that arrives upper-case with no Shift is the same fact, read from the event
     * that matters — and for a caseless script such as Arabic the two cases are equal, so no
     * hint is shown, which is correct: Caps Lock changes nothing there.
     */
    private void installCapsLockWatch() {
        rootPane.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (!event.getCode().isLetterKey()) {
                return;
            }
            setCapsLockAlert(isCapsLockOn(event));
        });
    }

    private static boolean isCapsLockOn(KeyEvent event) {
        String typed = event.getText();
        if (typed == null || typed.isEmpty() || !Character.isLetter(typed.charAt(0))) {
            return false;
        }
        boolean upper = typed.equals(typed.toUpperCase(Locale.ROOT));
        boolean lower = typed.equals(typed.toLowerCase(Locale.ROOT));
        if (upper == lower) {
            return false;
        }
        return upper && !event.isShiftDown();
    }

    private void setCapsLockAlert(boolean on) {
        if (capsLockAlert.isVisible() == on) {
            return;
        }
        capsLockAlert.setVisible(on);
        capsLockAlert.setManaged(on);
    }

    // ------------------------------------------------------------------
    // Remembered identifier
    // ------------------------------------------------------------------

    /**
     * Restores the identifier the operator asked to be remembered. The checkbox governs one
     * thing, exactly as its label says: the staff identifier is filled in for the next sign-in.
     * It cannot keep a session alive, because this screen has no session to keep — the shell
     * holds the signed-in account and signs it out on demand.
     */
    private void restoreRememberedIdentifier() {
        String remembered = rememberedIdentifier();
        if (remembered.isEmpty()) {
            return;
        }
        restoringRemembered = true;
        try {
            usernameField.setText(remembered);
            rememberMeCheckBox.setSelected(true);
        } finally {
            restoringRemembered = false;
        }
    }

    /** Saves or forgets the identifier as the box is ticked and unticked. */
    private void onRememberMeChanged(boolean remember) {
        if (restoringRemembered) {
            return;
        }
        if (remember) {
            String identifier = usernameField.getText() == null
                    ? "" : usernameField.getText().trim();
            storeRememberedIdentifier(identifier);
        } else {
            forgetRememberedIdentifier();
        }
    }

    /** The remembered identifier, or an empty string when none is stored or prefs are unavailable. */
    private static String rememberedIdentifier() {
        Preferences node = preferenceNode();
        if (node == null) {
            return "";
        }
        try {
            if (!node.getBoolean(PREF_REMEMBER, false)) {
                return "";
            }
            return node.get(PREF_IDENTIFIER, "");
        } catch (IllegalStateException | SecurityException unreadable) {
            return "";
        }
    }

    /** Stores the identifier; a blank one is not remembered, since there is nothing to fill in. */
    private void storeRememberedIdentifier(String identifier) {
        if (identifier == null || identifier.isEmpty()) {
            forgetRememberedIdentifier();
            return;
        }
        Preferences node = preferenceNode();
        if (node == null) {
            return;
        }
        try {
            node.putBoolean(PREF_REMEMBER, true);
            node.put(PREF_IDENTIFIER, identifier);
        } catch (IllegalStateException | SecurityException unwritable) {
            // The screen still signs in; it just will not remember across runs.
        }
    }

    private void forgetRememberedIdentifier() {
        Preferences node = preferenceNode();
        if (node == null) {
            return;
        }
        try {
            node.remove(PREF_IDENTIFIER);
            node.putBoolean(PREF_REMEMBER, false);
        } catch (IllegalStateException | SecurityException unwritable) {
            // Nothing to do: an unreadable preference store is the same as an empty one.
        }
    }

    /** This screen's preference node, or null where the platform gives us no store. */
    private static Preferences preferenceNode() {
        try {
            return Preferences.userNodeForPackage(LoginController.class);
        } catch (SecurityException | IllegalStateException unavailable) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // Forgot password
    // ------------------------------------------------------------------

    /** Resets are handled by the administrator — a real dialog, not a promise the screen breaks. */
    public void onForgotPassword() {
        M3Button gotIt = M3Button.text(I18n.tr("login.dialog.gotIt"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("login.dialog.title"),
                new Label(I18n.tr("login.dialog.body")),
                gotIt);
        dialog.setDefaultAction(gotIt::activate);
        gotIt.setOnAction(e -> dialog.hide());
        feedback.showDialog(dialog);
    }

    // ------------------------------------------------------------------
    // Password reveal
    // ------------------------------------------------------------------

    /**
     * Show/hide (eye) toggle: swaps the M3 field's own plain input with the masked
     * {@link PasswordField} alternate and flips its own glyph. The float state tracks both
     * inputs through {@link M3TextField#trackAlternateInput(TextField)}, so the label never
     * overlays the typed text in either mode, and both inputs carry the same prompt so the
     * placeholder survives the swap.
     */
    public void onTogglePasswordVisibility() {
        // The row is found through whichever input is on screen. Asking the field's own input for
        // its parent returned null once the masked input had replaced it, so the first click (and
        // every click after it) fell out of this method without doing anything: the eye was drawn
        // but dead.
        Node visibleNow = passwordRevealed ? passwordField.getInput() : passwordMasked;
        Node visibleNext = passwordRevealed ? passwordMasked : passwordField.getInput();
        if (!(visibleNow.getParent() instanceof HBox row)) {
            return;
        }
        int index = row.getChildren().indexOf(visibleNow);
        if (index < 0) {
            return;
        }
        row.getChildren().set(index, visibleNext);
        HBox.setHgrow(visibleNext, Priority.ALWAYS);
        passwordRevealed = !passwordRevealed;
        passwordToggleBtn.setGraphic(M3Icon.symbol(passwordRevealed ? "visibility_off" : "visibility"));
        passwordToggleBtn.setAccessibleText(I18n.tr(passwordRevealed
                ? "login.a11y.hidePassword" : "login.a11y.showPassword"));
        visibleNext.requestFocus();
        if (visibleNext instanceof TextField textField) {
            textField.positionCaret(textField.getText() == null ? 0 : textField.getText().length());
        }
    }

    /**
     * Capture hook: types a password and presses the eye, so a screenshot can show the revealed
     * field beside its hidden twin. The press goes through the button's own activation
     * ({@link io.m3fx.controls.common.PressableControl#activate()}), not around it.
     *
     * @param password the characters to put in the field before revealing it
     */
    public void revealPasswordForCapture(String password) {
        passwordField.getInput().setText(password);
        passwordToggleBtn.activate();
    }

    // ------------------------------------------------------------------
    // Reading direction
    // ------------------------------------------------------------------

    /**
     * Pins this screen's start-aligned groups to the reading start, and turns the submit arrow
     * with them. {@code Pos.CENTER_LEFT} is physical, so on its own it keeps the brand block and
     * the form rows on the left even when the shell mirrors the window for Arabic; the start
     * edge is the right one there, and an arrow that points forward in English points backwards
     * in Arabic. The direction is read from the node, not from a hardcoded language, so the
     * screen follows whatever the shell resolved for the scene.
     */
    private void applyTextDirection() {
        boolean rightToLeft =
                rootPane.getEffectiveNodeOrientation() == NodeOrientation.RIGHT_TO_LEFT;
        Pos start = rightToLeft ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT;
        feedbackBox.setAlignment(start);
        passwordRow.setAlignment(start);
        rememberRow.setAlignment(start);
        lockoutRow.setAlignment(start);
        String arrow = rightToLeft ? "arrow_back" : "arrow_forward";
        loginArrow.setSymbolName(arrow);
        loginArrow.setAccessibleText(arrow);
    }

    // ------------------------------------------------------------------
    // Shell handoff
    // ------------------------------------------------------------------

    /**
     * Navigates the shell to the dashboard by calling the shell's public
     * {@code onNavDashboard} — the same guarded shell lookup the other cross-screen actions use
     * (the shell publishes itself in the scene-root properties under
     * {@link AppShellController#SHELL_CONTROLLER_KEY}). Standalone previews answer via status message.
     */
    private void navigateToDashboard() {
        AppShellController shell = shellController();
        if (shell == null) {
            feedback.showStatus(I18n.tr("login.status.signedIn"));
            return;
        }
        shell.onNavDashboard();
    }

    /** Publishes the authenticated account to the shell chrome (the user chip: name + role). */
    private void publishSignedIn(String fullName, com.gym.model.StaffRole role) {
        AppShellController shell = shellController();
        if (shell != null) {
            shell.setSignedInUser(fullName, role);
        }
    }

    /** The shell controller hosting this screen, or null in standalone previews and tests. */
    private AppShellController shellController() {
        if (rootPane.getScene() == null
                || !(rootPane.getScene().getRoot() instanceof Parent sceneRoot)) {
            return null;
        }
        Object shell = sceneRoot.getProperties().get(AppShellController.SHELL_CONTROLLER_KEY);
        return shell instanceof AppShellController controller ? controller : null;
    }

    /**
     * Builds the masked {@link PasswordField} alternate (shown by default), gives it the
     * documented {@code m3-text-field-input} class so it inherits the field's tokens, registers
     * it as the float-state alternate, and mirrors text both ways so the typed password
     * survives the reveal swap.
     */
    private void buildMaskedInput() {
        passwordMasked = new PasswordField();
        for (String styleClass : passwordField.getInput().getStyleClass()) {
            if (!passwordMasked.getStyleClass().contains(styleClass)) {
                passwordMasked.getStyleClass().add(styleClass);
            }
        }
        if (!passwordMasked.getStyleClass().contains("m3-text-field-input")) {
            passwordMasked.getStyleClass().add("m3-text-field-input");
        }
        String prompt = I18n.tr("login.field.passwordPrompt");
        passwordMasked.setPromptText(prompt);
        // The revealed side keeps the same prompt, so the placeholder does not vanish on toggle.
        passwordField.getInput().setPromptText(prompt);
        passwordField.getInput().textProperty().addListener((obs, ov, nv) -> {
            if (syncingPasswordText) {
                return;
            }
            syncingPasswordText = true;
            passwordMasked.setText(nv);
            syncingPasswordText = false;
        });
        passwordMasked.textProperty().addListener((obs, ov, nv) -> {
            if (syncingPasswordText) {
                return;
            }
            syncingPasswordText = true;
            passwordField.getInput().setText(nv);
            syncingPasswordText = false;
        });
        passwordField.trackAlternateInput(passwordMasked);
        if (passwordField.getInput().getParent() instanceof HBox row) {
            row.getChildren().set(row.getChildren().indexOf(passwordField.getInput()), passwordMasked);
            HBox.setHgrow(passwordMasked, Priority.ALWAYS);
        }
    }

    /** Inline tray for the masked password field (it has no per-field error API). */
    private void showFeedback(String message) {
        feedbackLabel.setText(message);
        feedbackContainer.setVisible(true);
        feedbackContainer.setManaged(true);
    }

    /** Clears the inline tray and the identifier field error. */
    private void clearErrors() {
        usernameField.setError(false);
        usernameField.setSupportingText("");
        feedbackContainer.setVisible(false);
        feedbackContainer.setManaged(false);
    }

    /**
     * Hosts the shared feedback overlay on the scene root while this screen is visible. Attach
     * and detach are deferred with {@link Platform#runLater(Runnable) Platform.runLater} so the
     * children list of the scene root (or of the pane hosting this screen) is never mutated
     * re-entrantly while the shell swaps screen content.
     */
    private void installFeedbackLayer(Node anchor) {
        anchor.sceneProperty().addListener((obs, oldScene, scene) -> {
            if (scene != null && scene.getRoot() instanceof Pane root
                    && !root.getChildren().contains(feedback)) {
                root.getChildren().add(feedback);
            }
            if (scene != null) {
                // The scene is where the shell's orientation reaches this screen, so the
                // reading direction is settled here, not only at construction.
                applyTextDirection();
            }
            if (oldScene != null && oldScene.getRoot() instanceof Pane oldRoot) {
                // Deferred so a screen swap that is mid-mutation of the pane hosting the screen
                // never re-enters a JavaFX children list from inside this listener.
                Platform.runLater(() -> oldRoot.getChildren().remove(feedback));
            }
            if (oldScene != null && lockoutTicker != null) {
                // The screen is going away; its countdown must not outlive it.
                lockoutTicker.stop();
                lockoutTicker = null;
            }
        });
    }
}
