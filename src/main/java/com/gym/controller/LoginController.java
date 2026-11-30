package com.gym.controller;

import com.gym.ui.I18n;
import io.m3fx.controls.button.ButtonVariant;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.card.CardVariant;
import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.chip.ChipVariant;
import io.m3fx.controls.chip.M3Chip;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.effect.M3GlassPane;
import io.m3fx.controls.effect.M3ParticleCanvas;
import io.m3fx.controls.effect.M3PulseBeacon;
import io.m3fx.controls.effect.M3Scanline;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.iconbutton.IconButtonVariant;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.progress.M3CircularProgress;
import io.m3fx.controls.scene3d.M3GyroRing3D;
import io.m3fx.controls.selection.M3CheckBox;
import io.m3fx.controls.textfield.M3TextField;
import io.m3fx.controls.textfield.TextFieldVariant;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Controller for the in-gallery Authentication &amp; Security Portal — the
 * "Authentication Vault" screen the shell loads when the Apple-style launch gates are disabled
 * (tests, standalone previews, the legacy sign-out path) or picked from the command palette.
 * It is <b>not</b> the real sign-in gate: {@link LaunchGateController} owns the splash → login
 * → morph choreography. This gallery screen is demo-only — any non-empty staff identifier /
 * email plus a 4+ character password signs in; validation answers with inline field errors and
 * a snackbar, and success navigates the shell to the dashboard via the pinned
 * {@code navDashboard} rail button. Pure UI: strictly no backend, DAO, or database logic.
 *
 * <p>The node tree is built in {@link #buildView()} — the programmatic replacement for the
 * former login.fxml: same layers (ambient particles → acrylic blur canopy → split workspace →
 * toast host), same fx:id-named fields, same handlers.
 */
public class LoginController implements ScreenController {

    /** Demo password rule, matching the launch gate's rule (LaunchGateController). */
    private static final int MIN_PASSWORD_LENGTH = 4;

    // ---- View fields (the former fx:id injections, now built by buildView) ----
    @FXML private StackPane rootPane;
    @FXML private M3ParticleCanvas particleBackdrop;
    @FXML private M3GlassPane glassCanopy;
    @FXML private HBox mainHBox;
    @FXML private VBox heroViewport;
    @FXML private M3GyroRing3D kineticGyro;
    @FXML private M3Scanline hologramScanline;
    @FXML private M3PulseBeacon statusBeacon;
    @FXML private M3Chip securityBadgeChip;
    @FXML private StackPane cardGlow;
    @FXML private M3Card authCard;
    @FXML private StackPane feedbackContainer;
    @FXML private HBox feedbackBox;
    @FXML private M3Icon feedbackIcon;
    @FXML private Label feedbackLabel;
    @FXML private M3TextField usernameField;
    @FXML private Label usernameHelper;
    /** Password input: M3 wrapper whose inner input swaps masked (PasswordField) ↔ plain. */
    @FXML private M3TextField passwordField;
    private PasswordField passwordMasked;
    @FXML private M3IconButton passwordToggleBtn;
    @FXML private Label capsLockAlert;
    @FXML private M3CheckBox rememberMeCheckBox;
    @FXML private M3Button loginButton;
    @FXML private M3CircularProgress loginSpinner;
    @FXML private M3Button forgotPasswordButton;
    @FXML private StackPane authSnackbar;

    /** Hosts M3 snackbars and dialogs for this screen (attached to the scene root at runtime). */
    private final M3Overlay feedback = new M3Overlay();

    /** Whether the plain input is currently on screen (masked PasswordField by default). */
    private boolean passwordRevealed;
    /** Re-entrancy guard for the masked ↔ revealed text sync. */
    private boolean syncingPasswordText;

    /**
     * Builds the complete Authentication Vault view and initializes all behavior. Same ordering
     * semantics the FXMLLoader used to provide: the node tree exists and every field is
     * assigned before the former {@code initialize()} work runs.
     */
    public LoginController() {
        // The node tree lives in /fxml/login.fxml (openable in Scene Builder); loading it injects
        // every @FXML field below. Behavior that FXML cannot express stays here.
        rootPane = FxmlSupport.load(this, "login");
        buildMaskedInput();
        passwordToggleBtn.setOnAction(e -> onTogglePasswordVisibility());
        loginButton.setOnAction(e -> onLogin());
        forgotPasswordButton.setOnAction(e -> onForgotPassword());

        installFeedbackLayer(rootPane);
        passwordToggleBtn.setGraphic(M3Icon.symbol("visibility"));
        passwordToggleBtn.setAccessibleText(I18n.tr("login.a11y.showPassword"));
        // Editing again clears the inline tray and the field error.
        usernameField.textProperty().addListener((obs, ov, nv) -> clearErrors());

        passwordField.getInput().textProperty().addListener((obs, ov, nv) -> clearErrors());
    }

    /** Small label with one style class. */
    private static Label styledLabel(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().add(styleClass);
        return label;
    }

    @Override
    public Parent getRoot() {
        return rootPane;
    }

    /**
     * Demo sign-in (same rules as the launch gate): non-empty identifier, 4+ character
     * password. Problems get inline field errors plus a snackbar; success navigates the shell
     * to the dashboard via {@code navDashboard}.
     */
    public void onLogin() {
        String identifier = usernameField.getText() == null ? "" : usernameField.getText().trim();
        String password = passwordField.getInput().getText() == null
                ? "" : passwordField.getInput().getText();
        clearErrors();

        boolean identifierOk = !identifier.isEmpty();
        usernameField.setError(!identifierOk);
        if (!identifierOk) {
            usernameField.setSupportingText(I18n.tr("login.error.staffIdRequired"));
        }

        boolean passwordOk = password.length() >= MIN_PASSWORD_LENGTH;
        if (!passwordOk) {
            showFeedback(I18n.tr("login.error.passwordLength", MIN_PASSWORD_LENGTH));
        }

        if (!identifierOk || !passwordOk) {
            feedback.showSnackbar(I18n.tr("login.error.blocked"));
            return;
        }
        navigateToDashboard();
    }

    /** Demo answer for the reset link: resets are handled by the administrator — a real dialog. */
    public void onForgotPassword() {
        M3Button gotIt = M3Button.text(I18n.tr("login.dialog.gotIt"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("login.dialog.title"),
                new Label(I18n.tr("login.dialog.body")),
                gotIt);
        dialog.setDefaultAction(gotIt::activate);
        gotIt.setOnAction(e -> dialog.hide());
        feedback.showDialog(dialog);
    }

    /**
     * Show/hide (eye) toggle: swaps the M3 field's own plain input with the masked
     * {@link PasswordField} alternate and flips its own glyph. The float state tracks both
     * inputs through {@link M3TextField#trackAlternateInput(TextField)}, so the label never
     * overlays the typed text in either mode.
     */
    public void onTogglePasswordVisibility() {
        if (!(passwordField.getInput().getParent() instanceof HBox row)) {
            return;
        }
        Node visibleNow = passwordRevealed ? passwordField.getInput() : passwordMasked;
        Node visibleNext = passwordRevealed ? passwordMasked : passwordField.getInput();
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

    // ------------------------------------------------------------------
    // Demo auth helpers
    // ------------------------------------------------------------------

    /**
     * Navigates the shell to the dashboard by calling the shell's public
     * {@code onNavDashboard} — the same guarded shell lookup the other cross-screen actions use
     * (the shell publishes itself in the scene-root properties under
     * {@link AppShellController#SHELL_CONTROLLER_KEY}). Standalone previews answer via snackbar.
     */
    private void navigateToDashboard() {
        String standaloneAnswer = I18n.tr("login.snackbar.signedIn");
        if (rootPane.getScene() == null
                || !(rootPane.getScene().getRoot() instanceof Parent sceneRoot)) {
            feedback.showSnackbar(standaloneAnswer);
            return;
        }
        Object shell = sceneRoot.getProperties().get(AppShellController.SHELL_CONTROLLER_KEY);
        if (shell instanceof AppShellController controller) {
            controller.onNavDashboard();
            return;
        }
        feedback.showSnackbar(standaloneAnswer);
    }

    /**
     * Builds the masked {@link PasswordField} alternate (shown by default), styles it with the
     * M3 input classes, registers it as the float-state alternate, and mirrors text both ways
     * so the typed password survives the reveal swap.
     */
    private void buildMaskedInput() {
        passwordMasked = new PasswordField();
        passwordMasked.getStyleClass().addAll(passwordField.getInput().getStyleClass());
        passwordMasked.setPromptText(I18n.tr("login.field.passwordPrompt"));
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
            if (oldScene != null && oldScene.getRoot() instanceof Pane oldRoot) {
                // Deferred so a screen swap that is mid-mutation of the pane hosting the screen
                // never re-enters a JavaFX children list from inside this listener.
                Platform.runLater(() -> oldRoot.getChildren().remove(feedback));
            }
        });
    }
}
