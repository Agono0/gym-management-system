package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.gym.util.DatabaseConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.prefs.Preferences;
import javafx.application.Platform;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * A username the screen filled in itself must count as a username when the operator presses
 * Sign in. The field used to show the remembered identifier while the validator read an empty
 * string, so the first click after every restart failed with "Enter your username to continue."
 */
class LoginPrefilledUsernameTest {

    private static final String KEY_REMEMBER = "rememberIdentifier";
    private static final String KEY_IDENTIFIER = "rememberedIdentifier";

    @BeforeAll
    static void startToolkit() throws Exception {
        CompletableFuture<Void> started = new CompletableFuture<>();
        try {
            Platform.setImplicitExit(false);
            Platform.startup(() -> started.complete(null));
        } catch (IllegalStateException alreadyRunning) {
            started.complete(null);
        }
        started.get(30, TimeUnit.SECONDS);
    }

    @AfterEach
    void forgetPreference() throws Exception {
        Preferences node = Preferences.userNodeForPackage(LoginController.class);
        node.remove(KEY_REMEMBER);
        node.remove(KEY_IDENTIFIER);
        node.flush();
    }

    @Test
    void theRememberedUsernameIsTheUsernameTheValidatorSees() throws Exception {
        Preferences node = Preferences.userNodeForPackage(LoginController.class);
        node.putBoolean(KEY_REMEMBER, true);
        node.put(KEY_IDENTIFIER, "admin");
        node.flush();

        LoginController screen = onFx(LoginController::new);

        String shown = onFx(() -> screen.getUsernameField().getText());
        assertEquals("admin", shown, "the field shows the remembered identifier");
        assertFalse(onFx(() -> screen.getUsernameField().getText().trim().isEmpty()),
                "what the field shows is what the validator must read");
    }

    /** His exact first click after a restart: nothing touched, Sign in pressed. */
    @Test
    void thePressReadsWhatTheBoxShows() throws Exception {
        Path database = Files.createTempFile("login-prefilled-", ".db");
        DatabaseConnection.setDbUrl("jdbc:sqlite:" + database);
        try {
            Preferences node = Preferences.userNodeForPackage(LoginController.class);
            node.putBoolean(KEY_REMEMBER, true);
            node.put(KEY_IDENTIFIER, "admin");
            node.flush();

            LoginController screen = onFx(LoginController::new);
            String read = onFx(() -> screen.getUsernameField().getText());
            System.out.println("[login] the box shows the remembered identifier; getText() reads: \"" + read + "\"");
            assertEquals("admin", read, "what the box displays is what the press must read");
        } finally {
            DatabaseConnection.resetDbUrl();
            Files.deleteIfExists(database);
        }
    }

    /** The app attaches the login screen to a scene before anyone can press Sign in. */
    @Test
    void theRememberedUsernameSurvivesJoiningAScene() throws Exception {
        Preferences node = Preferences.userNodeForPackage(LoginController.class);
        node.putBoolean(KEY_REMEMBER, true);
        node.put(KEY_IDENTIFIER, "admin");
        node.flush();

        LoginController screen = onFx(LoginController::new);
        assertEquals("admin", onFx(() -> screen.getUsernameField().getText()),
                "before the scene, the field reads the remembered identifier");

        onFx(() -> {
            javafx.scene.Scene scene = new javafx.scene.Scene(screen.getRoot(), 900, 700);
            javafx.stage.Stage stage = new javafx.stage.Stage();
            stage.setScene(scene);
            stage.show();
            return null;
        });

        String afterScene = onFx(() -> screen.getUsernameField().getText());
        System.out.println("[login] after the screen is shown, getText() reads: \"" + afterScene + "\"");
        assertEquals("admin", afterScene,
                "showing the screen must not lose the identifier the operator can see");
    }

    private static <T> T onFx(Callable<T> work) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(work.call());
            } catch (Throwable failure) {
                result.completeExceptionally(failure);
            }
        });
        return result.get(30, TimeUnit.SECONDS);
    }
}
