package com.gym.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.exception.PermissionDeniedException;
import com.gym.exception.ValidationException;
import com.gym.model.Permission;
import com.gym.model.StaffRole;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.geometry.Point2D;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The courtesy half of the permission work: a control the operator may not use is disabled, and the
 * reason it gives is in the operator's own language rather than the English sentence the DAO logs.
 *
 * <p>The reason is not an ordinary tooltip on the control, because a disabled node in JavaFX takes
 * no pointer events and such a tooltip never appears. So the test does what the operator does: it
 * puts the control on a stage, moves the pointer over it, and asks whether the popup is actually
 * showing. Asserting that a tooltip object is attached is what let the invisible version pass.
 */
class PermissionGateTest {

    private static Locale originalLocale;

    @BeforeAll
    static void startToolkit() throws Exception {
        originalLocale = I18n.locale();
        CompletableFuture<Void> started = new CompletableFuture<>();
        try {
            Platform.setImplicitExit(false);
            Platform.startup(() -> started.complete(null));
        } catch (IllegalStateException alreadyRunning) {
            started.complete(null);
        }
        started.get(30, TimeUnit.SECONDS);
    }

    @AfterAll
    static void restoreLocale() {
        I18n.setLocale(originalLocale);
        SessionContext.signedIn("test operator", StaffRole.ADMIN);
    }

    private static <T> T fx(Supplier<T> action) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(action.get());
            } catch (Throwable failure) {
                result.completeExceptionally(failure);
            }
        });
        return result.get(30, TimeUnit.SECONDS);
    }

    /** A shown window with one button in it, so pointer events and popups are real. */
    private record Screen(Stage stage, StackPane root, Button button) {
    }

    private static Screen screenWithButton() throws Exception {
        return fx(() -> {
            Button button = new Button("Void");
            button.setPrefSize(160, 40);
            StackPane root = new StackPane(button);
            Stage stage = new Stage();
            stage.setScene(new Scene(root, 400, 200));
            stage.show();
            return new Screen(stage, root, button);
        });
    }

    /** Moves the pointer to a point inside a node, the way a hand would. */
    private static void movePointerOver(StackPane root, javafx.scene.Node target, double localX,
            double localY) throws Exception {
        fx(() -> {
            Point2D scenePoint = target.localToScene(localX, localY);
            Event.fireEvent(root, new MouseEvent(MouseEvent.MOUSE_MOVED, scenePoint.getX(),
                    scenePoint.getY(), scenePoint.getX(), scenePoint.getY(), MouseButton.NONE, 0,
                    false, false, false, false, false, false, false, false, false, false,
                    new PickResult(target, localX, localY)));
            return null;
        });
    }

    /** A refusal as a screen catches it: the exception carries the action and the roles. */
    @Test
    void theRefusalIsReadInTheOperatorsOwnLanguage() {
        PermissionDeniedException refused = new PermissionDeniedException("Only a manager may do it",
                Permission.PAYMENT_VOID, StaffRole.MANAGER, StaffRole.STAFF);
        try {
            I18n.setLocale(Locale.ENGLISH);
            String english = PermissionGate.message(refused);
            assertTrue(english.contains("void a payment"), english);
            assertTrue(english.contains("a manager or an admin"), english);

            I18n.setLocale(Locale.forLanguageTag("ar"));
            String arabic = PermissionGate.message(refused);
            assertTrue(arabic.contains("إلغاء دفعة"), arabic);
            assertTrue(arabic.contains("مدير أو مدير النظام"), arabic);
            assertTrue(arabic.contains("موظف"), arabic);
        } finally {
            I18n.setLocale(originalLocale);
        }
    }

    /** Anything that is not a permission refusal is shown as it is, not reshaped into one. */
    @Test
    void anotherFailureIsShownAsItIs() {
        assertEquals("Rule 12: no target",
                PermissionGate.message(new ValidationException("Rule 12: no target")));
    }

    /**
     * The reason must appear on screen when the pointer is over a disabled control, and only then.
     * This is the assertion the old version could not make, because a tooltip attached to a
     * disabled node never shows.
     */
    @Test
    void theReasonShowsWhileThePointerIsOverADisabledControl() throws Exception {
        try {
            I18n.setLocale(Locale.ENGLISH);
            SessionContext.signedIn("agreement", StaffRole.STAFF);
            Screen screen = screenWithButton();
            fx(() -> PermissionGate.apply(screen.button(), Permission.TRAINER_EDIT));

            assertTrue(screen.button().isDisabled(), "a staff member may not edit coach data");
            Tooltip reason = PermissionGate.reasonFor(screen.button());
            assertNotNull(reason, "the disabled control carries a reason");
            assertTrue(reason.getText().contains("edit coach data"), reason.getText());

            movePointerOver(screen.root(), screen.button(), 10, 10);
            assertTrue(reason.isShowing(), "the reason is on screen while the pointer is over it");

            movePointerOver(screen.root(), screen.root(), 2, 2);
            assertFalse(reason.isShowing(), "the reason goes away when the pointer leaves it");

            fx(() -> {
                screen.stage().hide();
                return null;
            });
        } finally {
            I18n.setLocale(originalLocale);
            SessionContext.signedIn("test operator", StaffRole.ADMIN);
        }
    }

    /** A control the matrix allows gets no reason and stays usable, so the gate is inert there. */
    @Test
    void anAllowedControlIsLeftAlone() throws Exception {
        SessionContext.signedIn("agreement", StaffRole.ADMIN);
        Screen screen = screenWithButton();
        boolean allowed = fx(() -> PermissionGate.apply(screen.button(), Permission.TRAINER_EDIT));
        assertTrue(allowed, "an admin may edit coach data");
        assertFalse(screen.button().isDisabled(), "the control stays usable for an admin");
        assertNull(PermissionGate.reasonFor(screen.button()), "nothing to explain when it is allowed");
        fx(() -> {
            screen.stage().hide();
            return null;
        });
    }

    /** The reason speaks the UI's language, not the DAO's. */
    @Test
    void theReasonIsTranslated() throws Exception {
        try {
            I18n.setLocale(Locale.forLanguageTag("ar"));
            SessionContext.signedIn("agreement", StaffRole.STAFF);
            Screen screen = screenWithButton();
            fx(() -> PermissionGate.apply(screen.button(), Permission.MEDICAL_DELETE));
            assertTrue(screen.button().isDisabled(), "a staff member may not delete a medical record");
            String reason = PermissionGate.reasonFor(screen.button()).getText();
            assertTrue(reason.contains("حذف سجل طبي"), reason);
            assertTrue(reason.contains("مدير النظام"), reason);
            fx(() -> {
                screen.stage().hide();
                return null;
            });
        } finally {
            I18n.setLocale(originalLocale);
            SessionContext.signedIn("test operator", StaffRole.ADMIN);
        }
    }

    /**
     * The invariant the composition exists for: a screen's own condition may narrow what is
     * offered, and the matrix is the floor, so a line of screen code that runs later and passes
     * false cannot hand back an action the matrix forbids.
     */
    @Test
    void aScreenCannotWidenWhatTheMatrixForbids() throws Exception {
        SessionContext.signedIn("agreement", StaffRole.STAFF);
        Button button = fx(Button::new);
        fx(() -> {
            PermissionGate.setDisabled(button, Permission.TRAINER_EDIT, false);
            return null;
        });
        assertTrue(button.isDisabled(), "the screen's own reason was none, but the matrix forbids it");

        fx(() -> {
            PermissionGate.setDisabled(button, Permission.CUSTOMER_WRITE, false);
            return null;
        });
        assertFalse(button.isDisabled(), "a staff member may change a member");
        fx(() -> {
            PermissionGate.setDisabled(button, Permission.CUSTOMER_WRITE, true);
            return null;
        });
        assertTrue(button.isDisabled(), "the screen's own reason still narrows what is offered");
        SessionContext.signedIn("test operator", StaffRole.ADMIN);
    }
}
