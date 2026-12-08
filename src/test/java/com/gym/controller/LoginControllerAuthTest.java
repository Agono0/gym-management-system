package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.ui.Data;
import com.gym.util.DatabaseConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The sign-out screen signs in through the real credential check (rule 16). A password that is
 * merely four characters long, and a wrong password for a real account, are both refused: the
 * screen no longer signs anyone in on "any non-empty identifier plus four characters", which is
 * what the demo console did. Runs against an isolated temp SQLite file through the same
 * {@link Data#ensureReady()} bootstrap the screen itself uses.
 */
class LoginControllerAuthTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabase() throws Exception {
        CompletableFuture<Void> started = new CompletableFuture<>();
        try {
            Platform.setImplicitExit(false);
            Platform.startup(() -> started.complete(null));
        } catch (IllegalStateException alreadyRunning) {
            started.complete(null);
        }
        started.get(30, TimeUnit.SECONDS);
        tempDir = Files.createTempDirectory("gym-login-screen-auth-test");
        DatabaseConnection.setDbUrl("jdbc:sqlite:"
                + tempDir.resolve("gym.db").toAbsolutePath().toString().replace('\\', '/'));
        Data.ensureReady(); // initializeDatabase + DemoSeeder (the seeded admin account)
    }

    @AfterAll
    static void releaseDatabase() throws Exception {
        DatabaseConnection.resetDbUrl();
        try (var files = Files.walk(tempDir)) {
            files.sorted(Comparator.reverseOrder()).forEach(file -> file.toFile().delete());
        }
    }

    @Test
    void fourCharacterPasswordIsNotEnough() throws Exception {
        assertRefused("admin", "abcd");
    }

    @Test
    void wrongPasswordIsRefused() throws Exception {
        assertRefused("admin", "not-the-real-password");
    }

    /** Types the credentials into the screen, presses sign-in and waits for the check to end. */
    private void assertRefused(String identifier, String password) throws Exception {
        LoginController controller = signIn(identifier, password);
        assertFalse(signingIn(controller), "the credential check must finish");
        assertTrue(usernameError(controller), "a refused sign-in marks the identifier field");
    }

    private LoginController signIn(String identifier, String password) throws Exception {
        CompletableFuture<LoginController> built = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                LoginController controller = new LoginController();
                controller.getUsernameField().setText(identifier);
                controller.getPasswordField().getInput().setText(password);
                controller.onLogin();
                built.complete(controller);
            } catch (Throwable failure) {
                built.completeExceptionally(failure);
            }
        });
        LoginController controller = built.get(60, TimeUnit.SECONDS);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
        while (signingIn(controller) && System.nanoTime() < deadline) {
            Thread.sleep(50);
        }
        return controller;
    }

    private static boolean signingIn(LoginController controller) throws Exception {
        CompletableFuture<Boolean> answer = new CompletableFuture<>();
        Platform.runLater(() -> answer.complete(controller.isSigningIn()));
        return answer.get(30, TimeUnit.SECONDS);
    }

    private static boolean usernameError(LoginController controller) throws Exception {
        CompletableFuture<Boolean> answer = new CompletableFuture<>();
        Platform.runLater(() -> answer.complete(controller.getUsernameField().isError()));
        return answer.get(30, TimeUnit.SECONDS);
    }
}
