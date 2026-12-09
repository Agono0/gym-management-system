package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.dao.AdministratorDao;
import com.gym.model.Administrator;
import com.gym.model.StaffRole;
import com.gym.ui.I18n;
import com.gym.ui.SessionContext;
import com.gym.util.DatabaseConnection;
import com.gym.util.Passwords;
import io.m3fx.controls.textfield.M3TextField;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The two halves of the staff override that an operator meets before anything is written: what the
 * sheet refuses, and what the confirm says.
 *
 * <p>A trial operator typed "abc" into both password boxes, pressed Execute, and was asked to
 * confirm the change; the refusal only arrived after the confirm was accepted, and it arrived as
 * two messages on two identical values - the length rule on the first box and a stale mismatch on
 * the second. And the confirm itself said only "Apply this change?", naming neither the person, nor
 * the field, nor what it becomes, on a screen whose Delete dialog already names its subject.
 *
 * <p>Both are driven the way the operator drives them: the real controller, the real sheet, the
 * real button.
 */
class StaffOverrideDialogTest {

    private Path databaseFile;
    private Administrator operator;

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

    @BeforeEach
    void freshDatabase() throws Exception {
        databaseFile = Files.createTempFile("staff-override-", ".db");
        DatabaseConnection.setDbUrl("jdbc:sqlite:" + databaseFile);
        DatabaseConnection.initializeDatabase();
        SessionContext.signedIn("Nour El-Sayed", StaffRole.ADMIN);
        operator = new AdministratorDao().insert(new Administrator(0, "Test Operator",
                "testoperator", Passwords.hash("pass1234".toCharArray()), StaffRole.MANAGER,
                "01000000000", "", true, LocalDate.now().toString()));
    }

    @AfterEach
    void dropDatabase() throws Exception {
        SessionContext.signedOut();
        DatabaseConnection.resetDbUrl();
        Files.deleteIfExists(databaseFile);
    }

    @Test
    void aShortPasswordIsRefusedBeforeAnyConfirmOpens() throws Exception {
        StaffController screen = onFx(StaffController::new);
        onFx(() -> {
            screen.selectStaffForTest(operator);
            screen.onResetPasswordClick();
        });
        onFx(() -> {
            screen.overrideFieldForTest(1).setText("abc");
            screen.overrideFieldForTest(2).setText("abc");
            screen.onExecuteOverride();
        });

        M3TextField first = onFx(() -> screen.overrideFieldForTest(1));
        M3TextField second = onFx(() -> screen.overrideFieldForTest(2));
        String firstMessage = onFx(first::getSupportingText);
        String secondMessage = onFx(second::getSupportingText);

        assertTrue(firstMessage != null && !firstMessage.isBlank(),
                "the sheet answers the short password where it is typed, before any confirm opens");
        assertFalse(I18n.tr("staff.field.passwordMismatch").equals(secondMessage),
                "two equal values can never be a mismatch: " + secondMessage);
        assertTrue(onFx(() -> dialogsIn(screen)).isEmpty(),
                "no confirm dialog stands in front of a change the sheet already refuses");

        Administrator stored = new AdministratorDao().findById(operator.getId());
        assertTrue(Passwords.verify("pass1234".toCharArray(), stored.getPasswordHash()),
                "nothing was written");
    }

    @Test
    void theConfirmNamesThePersonAndWhatHappensToTheOldPassword() throws Exception {
        StaffController screen = onFx(StaffController::new);
        onFx(() -> {
            screen.selectStaffForTest(operator);
            screen.onResetPasswordClick();
        });
        onFx(() -> {
            screen.overrideFieldForTest(1).setText("brandnew1");
            screen.overrideFieldForTest(2).setText("brandnew1");
            screen.onExecuteOverride();
        });

        List<Node> dialogs = onFx(() -> dialogsIn(screen));
        assertFalse(dialogs.isEmpty(), "a usable change still confirms before it is written");
        String words = onFx(() -> allText(dialogs.get(0)));

        assertTrue(words.contains(operator.getFullName()),
                "the confirm names the person it acts on: " + words);
        assertTrue(words.contains("old password stops working"),
                "and says what happens to the password that was there: " + words);
        assertFalse(words.contains("Apply this change?"),
                "the generic title is what left the operator guessing: " + words);
    }

    @Test
    void theAddStaffIntroCitesNoSpecNumber() {
        String intro = I18n.tr("staff.add.intro");
        assertFalse(intro.toLowerCase(java.util.Locale.ROOT).contains("rule"),
                "a rule number is an internal reference the operator has never seen: " + intro);
    }

    // --- helpers -------------------------------------------------------

    private static <T> T onFx(Callable<T> work) throws Exception {
        AtomicReference<T> result = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.set(work.call());
            } catch (Throwable thrown) {
                failure.set(thrown);
            } finally {
                done.complete(null);
            }
        });
        done.get(30, TimeUnit.SECONDS);
        if (failure.get() != null) {
            throw new AssertionError(failure.get());
        }
        return result.get();
    }

    private static void onFx(Runnable work) throws Exception {
        onFx(() -> {
            work.run();
            return null;
        });
    }

    /** Every dialog node standing in the screen's overlay right now. */
    private static List<Node> dialogsIn(StaffController screen) {
        List<Node> found = new ArrayList<>();
        collectDialogs(screen.feedbackForTest(), found);
        return found;
    }

    private static void collectDialogs(Node node, List<Node> found) {
        if (node.getClass().getSimpleName().contains("Dialog")) {
            found.add(node);
            return;
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                collectDialogs(child, found);
            }
        }
    }

    /** Every word drawn inside one node, so a test can read what the operator reads. */
    private static String allText(Node node) {
        StringBuilder words = new StringBuilder();
        if (node instanceof Label label && label.getText() != null) {
            words.append(label.getText()).append(' ');
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                words.append(allText(child));
            }
        }
        return words.toString();
    }
}
