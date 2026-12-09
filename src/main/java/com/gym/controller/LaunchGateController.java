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

public class LaunchGateController implements ScreenController {



    private AppShellController shell;

    @FXML private StackPane gateOverlay;
    @FXML private Region scrim;
    @FXML private StackPane gateLayer;
    @FXML private M3Card loginCard;
    @FXML private M3TextField usernameField;
    @FXML private M3TextField passwordField;
    @FXML private StackPane capsHint;
    @FXML private Label errorCaption;
    @FXML private M3Button signInButton;
    @FXML private M3LinearProgress signInBeat;
    @FXML private Label demoHint;

    private TextField passwordPlain;
    private PasswordField passwordMasked;
    private M3IconButton passwordToggle;
    private boolean passwordHidden = true;
    private boolean syncingPassword;
    private boolean signingIn;
    private int gateGeneration;
    private boolean gateShowing;

    private final StringProperty realPassword = new SimpleStringProperty("");

    public LaunchGateController() {
        this(null);
    }

    public LaunchGateController(AppShellController shell) {
        this.shell = shell;
        gateOverlay = FxmlSupport.load(this, "launch-gate");
        wireView();
    }

    @Override
    public Parent getRoot() {
        return gateOverlay;
    }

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


    public void beginLaunchGates() {
        Platform.runLater(() -> {
            if (!ensureOverlayBuilt()) {
                return;
            }
            resetGateState();
            gateLayer.setVisible(true);
            loginCard.setVisible(true);
            gateShowing = true;
            prewarmDashboard();
            focusUsernameAfterLayout();
        });
    }

    public void showLoginGate() {
        Platform.runLater(() -> {
            if (gateShowing) {
                return;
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

    public boolean isGateShowing() {
        return gateShowing;
    }


    private boolean ensureOverlayBuilt() {
        if (gateOverlay == null) {
            System.err.println("Launch gates: view missing — gates disabled.");
            return false;
        }
        if (gateOverlay.getParent() instanceof Pane) {
            return true;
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
        rootPane.getChildren().add(gateOverlay);
        return true;
    }

    private void buildPasswordInput() {
        passwordPlain = passwordField.getInput();
        passwordPlain.setPromptText(I18n.tr("gate.field.passwordPrompt"));
        passwordMasked = new PasswordField();
        passwordMasked.getStyleClass().addAll(passwordPlain.getStyleClass());
        passwordMasked.setPromptText(I18n.tr("gate.field.passwordPrompt"));
        passwordField.trackAlternateInput(passwordMasked);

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

        passwordHidden = true;
        if (passwordPlain.getParent() instanceof HBox row) {
            row.getChildren().set(row.getChildren().indexOf(passwordPlain), passwordMasked);
            HBox.setHgrow(passwordMasked, Priority.ALWAYS);
        } else {
            System.err.println("Launch gates: password input row not found — reveal toggle disabled.");
            passwordToggle.setVisible(false);
        }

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

    private M3IconButton buildPasswordToggle() {
        passwordToggle = M3IconButton.standard(M3Icon.symbol("visibility"));
        passwordToggle.setAccessibleText(I18n.tr(passwordHidden
                ? "gate.a11y.showPassword" : "gate.a11y.hidePassword"));
        passwordToggle.setOnAction(e -> togglePasswordVisibility());
        return passwordToggle;
    }

    private void togglePasswordVisibility() {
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
            togglePasswordVisibility();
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
                        return;
                    }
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

    private void signInFailure(String message, M3TextField offendingField) {
        signingIn = false;
        signInButton.setDisable(false);
        signInButton.setText(I18n.tr("gate.action.signin"));
        signInBeat.setVisible(false);
        signInBeat.setManaged(false);
        signInBeat.setProgress(0);
        showValidationError(message, offendingField);
    }


    private void completeSignIn() {
        removeOverlay();
    }

    private void removeOverlay() {
        if (gateOverlay != null && gateOverlay.getParent() instanceof Pane parent) {
            parent.getChildren().remove(gateOverlay);
        }
        gateShowing = false;
        signingIn = false;
        if (shell != null) {
            try {
                shell.settleCurrentPage();
            } catch (Throwable t) {
                System.err.println("Launch gates: page settle skipped (" + t + ")");
            }
        }
    }
}
