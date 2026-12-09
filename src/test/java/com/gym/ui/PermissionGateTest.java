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
import javafx.scene.control.Button;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The courtesy half of the permission work: a control the operator may not use is disabled, and the
 * reason it gives is in the operator's own language rather than the English sentence the DAO logs.
 *
 * <p>This is a node-level check, not a screenshot. It proves the gate disables the control and puts
 * the translated line on it; it cannot show how that reads on a screen.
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
            assertTrue(arabic.contains("مدير أو أدمن"), arabic);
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

    /** A staff member gets the control disabled with the reason on it; an admin gets it usable. */
    @Test
    void theControlIsDisabledWithTheRoleItNeeds() throws Exception {
        try {
            I18n.setLocale(Locale.ENGLISH);
            SessionContext.signedIn("agreement", StaffRole.STAFF);
            Button staffButton = fx(Button::new);
            boolean allowedForStaff = fx(() -> PermissionGate.apply(staffButton, Permission.TRAINER_EDIT));
            assertFalse(allowedForStaff, "a staff member may not edit coach data");
            assertTrue(staffButton.isDisabled(), "the control is disabled for a staff member");
            assertNotNull(staffButton.getTooltip(), "the disabled control says why");
            String tooltip = staffButton.getTooltip().getText();
            assertTrue(tooltip.contains("edit coach data"), tooltip);
            assertTrue(tooltip.contains("a manager or an admin"), tooltip);

            SessionContext.signedIn("agreement", StaffRole.ADMIN);
            Button adminButton = fx(Button::new);
            boolean allowedForAdmin = fx(() -> PermissionGate.apply(adminButton, Permission.TRAINER_EDIT));
            assertTrue(allowedForAdmin, "an admin may edit coach data");
            assertFalse(adminButton.isDisabled(), "the control stays usable for an admin");
            assertNull(adminButton.getTooltip(), "no reason to give when there is nothing to explain");

            SessionContext.signedOut();
            Button signedOutButton = fx(Button::new);
            fx(() -> PermissionGate.apply(signedOutButton, Permission.TRAINER_EDIT));
            assertTrue(signedOutButton.isDisabled(), "nobody signed in is not an allowance");
            assertTrue(signedOutButton.getTooltip().getText().contains("no operator is signed in"),
                    signedOutButton.getTooltip().getText());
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

    /** The tooltip speaks the UI's language, not the DAO's. */
    @Test
    void theTooltipIsTranslated() throws Exception {
        try {
            I18n.setLocale(Locale.forLanguageTag("ar"));
            SessionContext.signedIn("agreement", StaffRole.STAFF);
            Button button = fx(Button::new);
            fx(() -> PermissionGate.apply(button, Permission.MEDICAL_DELETE));
            assertTrue(button.isDisabled(), "a staff member may not delete a medical record");
            String tooltip = button.getTooltip().getText();
            assertTrue(tooltip.contains("حذف سجل طبي"), tooltip);
            assertTrue(tooltip.contains("أدمن"), tooltip);
        } finally {
            I18n.setLocale(originalLocale);
            SessionContext.signedIn("test operator", StaffRole.ADMIN);
        }
    }
}
