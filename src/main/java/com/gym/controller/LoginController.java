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

public class LoginController implements ScreenController {

    private static final int LOCKOUT_THRESHOLD = 5;
    private static final int LOCKOUT_FIRST_SECONDS = 60;
    private static final int LOCKOUT_MAX_SECONDS = 300;
    private static final String PREF_REMEMBER = "rememberIdentifier";
    private static final String PREF_IDENTIFIER = "rememberedIdentifier";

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
    @FXML private HBox passwordRow;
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
    @FXML private HBox lockoutRow;
    @FXML private M3CircularProgress lockoutRing;
    @FXML private Label lockoutLabel;

    private final M3Overlay feedback = new M3Overlay();

    private boolean passwordRevealed;
    private boolean signingIn;
    private boolean syncingPasswordText;
    private boolean restoringRemembered;
    private int failedAttempts;
    private int lockoutCount;
    private int lockoutSeconds;
    private int lockoutTotalSeconds;
    private boolean lockedOut;
    private Timeline lockoutTicker;

    public LoginController() {
        rootPane = FxmlSupport.load(this, "login");
        buildMaskedInput();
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
        usernameField.textProperty().addListener((obs, ov, nv) -> clearErrors());
        passwordField.getInput().textProperty().addListener((obs, ov, nv) -> clearErrors());
    }

    @Override
    public Parent getRoot() {
        return rootPane;
    }

    M3TextField getUsernameField() {
        return usernameField;
    }

    M3TextField getPasswordField() {
        return passwordField;
    }

    boolean isSigningIn() {
        return signingIn;
    }

    boolean isLockedOut() {
        return lockedOut;
    }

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

    private void registerFailedAttempt() {
        failedAttempts++;
        if (failedAttempts >= LOCKOUT_THRESHOLD) {
            startLockout();
        }
    }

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

    private void tickLockout() {
        lockoutSeconds--;
        if (lockoutSeconds <= 0) {
            endLockout();
            return;
        }
        showLockoutCopy();
    }

    private void showLockoutCopy() {
        lockoutLabel.setText(I18n.tr("login.lockout.countdown", lockoutSeconds));
        lockoutRing.setProgress(lockoutTotalSeconds == 0
                ? 0 : (double) lockoutSeconds / lockoutTotalSeconds);
    }

    private void setLockedOut(boolean locked) {
        lockedOut = locked;
        usernameField.setDisable(locked);
        passwordField.setDisable(locked);
        rememberMeCheckBox.setDisable(locked);
        loginButton.setDisable(locked);
        forgotPasswordButton.setVariant(locked ? ButtonVariant.TONAL : ButtonVariant.TEXT);
        lockoutRow.setVisible(locked);
        lockoutRow.setManaged(locked);
    }

    private void endLockout() {
        if (lockoutTicker != null) {
            lockoutTicker.stop();
            lockoutTicker = null;
        }
        lockoutSeconds = 0;
        lockoutRing.setProgress(0);
        setLockedOut(false);
    }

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
        }
    }

    private static Preferences preferenceNode() {
        try {
            return Preferences.userNodeForPackage(LoginController.class);
        } catch (SecurityException | IllegalStateException unavailable) {
            return null;
        }
    }

    public void onForgotPassword() {
        M3Button gotIt = M3Button.text(I18n.tr("login.dialog.gotIt"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("login.dialog.title"),
                new Label(I18n.tr("login.dialog.body")),
                gotIt);
        dialog.setDefaultAction(gotIt::activate);
        gotIt.setOnAction(e -> dialog.hide());
        feedback.showDialog(dialog);
    }

    public void onTogglePasswordVisibility() {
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

    public void revealPasswordForCapture(String password) {
        passwordField.getInput().setText(password);
        passwordToggleBtn.activate();
    }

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

    private void navigateToDashboard() {
        AppShellController shell = shellController();
        if (shell == null) {
            feedback.showStatus(I18n.tr("login.status.signedIn"));
            return;
        }
        shell.onNavDashboard();
    }

    private void publishSignedIn(String fullName, com.gym.model.StaffRole role) {
        AppShellController shell = shellController();
        if (shell != null) {
            shell.setSignedInUser(fullName, role);
        }
    }

    private AppShellController shellController() {
        if (rootPane.getScene() == null
                || !(rootPane.getScene().getRoot() instanceof Parent sceneRoot)) {
            return null;
        }
        Object shell = sceneRoot.getProperties().get(AppShellController.SHELL_CONTROLLER_KEY);
        return shell instanceof AppShellController controller ? controller : null;
    }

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

    private void showFeedback(String message) {
        feedbackLabel.setText(message);
        feedbackContainer.setVisible(true);
        feedbackContainer.setManaged(true);
    }

    private void clearErrors() {
        usernameField.setError(false);
        usernameField.setSupportingText("");
        feedbackContainer.setVisible(false);
        feedbackContainer.setManaged(false);
    }

    private void installFeedbackLayer(javafx.scene.layout.Pane root) {
        if (!root.getChildren().contains(feedback)) {
            root.getChildren().add(feedback);
        }
    }
}
