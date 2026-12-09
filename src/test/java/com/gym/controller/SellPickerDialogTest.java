package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.dao.CustomerDao;
import com.gym.dao.MembershipDao;
import com.gym.model.Customer;
import com.gym.model.CustomerStatus;
import com.gym.model.Membership;
import com.gym.model.PlanType;
import com.gym.model.StaffRole;
import com.gym.ui.SessionContext;
import com.gym.util.DatabaseConnection;
import io.m3fx.controls.button.M3Button;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ListView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The "Sell a plan" picker, driven the way the operator drives it: a real screen, the real
 * buttons, a real sale.
 *
 * <p>It is the one dialog that was not on the app's dialog layer, so it is the one whose move
 * there could change the sale: the member step, the plan step, and the sale that follows must
 * stay in that order, and a click outside must not quietly throw the half-done sale away.
 */
class SellPickerDialogTest {

    private Path databaseFile;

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
        databaseFile = Files.createTempFile("sell-picker-", ".db");
        DatabaseConnection.setDbUrl("jdbc:sqlite:" + databaseFile);
        DatabaseConnection.initializeDatabase();
        SessionContext.signedIn("Nour El-Sayed", StaffRole.ADMIN);
    }

    @AfterEach
    void dropDatabase() throws Exception {
        SessionContext.signedOut();
        DatabaseConnection.resetDbUrl();
        Files.deleteIfExists(databaseFile);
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

    private static void await(BooleanSupplier condition, String message) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (System.nanoTime() < deadline) {
            if (fx(condition::getAsBoolean)) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError(message);
    }

    /** A screen with one sellable member on it, and the picker opened from the sell button. */
    private record Open(MembershipController controller, Parent root, Stage stage, Customer member) {

        Node panel() {
            return root.lookup("#memberPickerPanel");
        }

        Node scrim() {
            return root.lookup(".m3-scrim");
        }

        void close() {
            stage.hide();
        }
    }

    private Open openThePicker() throws Exception {
        Customer member = new CustomerDao().insert(new Customer(0, "Mona Adel",
                "01000000001", "", "", "", "", "Sara Adel", "01000000002",
                CustomerStatus.ACTIVE, LocalDate.now().toString(), null));
        MembershipController controller = fx(() -> (MembershipController) Screen.MEMBERSHIP.create());
        Parent root = controller.getRoot();
        Stage stage = fx(() -> {
            Stage window = new Stage();
            window.setScene(new Scene(root, 1280, 800));
            window.show();
            return window;
        });
        fx(() -> {
            controller.openSellPickerForCapture();
            return null;
        });
        await(() -> root.lookup("#memberPickerPanel") != null,
                "the sell button opens the member picker");
        fx(() -> {
            root.applyCss();
            root.layout();
            return null;
        });
        return new Open(controller, root, stage, member);
    }

    private static void clickScrim(Open open) throws Exception {
        fx(() -> {
            Event.fireEvent(open.scrim(), new MouseEvent(MouseEvent.MOUSE_CLICKED, 10, 10, 10, 10,
                    MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, true,
                    false, false, null));
            return null;
        });
        Thread.sleep(200);
    }

    @Test
    void theMemberStepClosesOnAClickOutsideAndOnEscape() throws Exception {
        Open open = openThePicker();
        try {
            clickScrim(open);
            assertNull(fx(() -> open.root().lookup("#memberPickerPanel")),
                    "a click outside the member step closes it");

            fx(() -> {
                open.controller().openSellPickerForCapture();
                return null;
            });
            await(() -> open.root().lookup("#memberPickerPanel") != null, "the picker reopens");
            fx(() -> {
                Event.fireEvent(open.panel(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "",
                        KeyCode.ESCAPE, false, false, false, false));
                return null;
            });
            Thread.sleep(200);
            assertNull(fx(() -> open.root().lookup("#memberPickerPanel")),
                    "Escape closes the member step too");
        } finally {
            fx(() -> {
                open.close();
                return null;
            });
        }
    }

    @Test
    void thePlanStepKeepsTheMemberAndOnlyItsOwnButtonsCloseIt() throws Exception {
        Open open = openThePicker();
        try {
            chooseTheMember(open);
            assertNotNull(fx(() -> open.root().lookup("#memberPickerPlans")),
                    "choosing a member leads to the plan step");

            clickScrim(open);
            assertNotNull(fx(() -> open.root().lookup("#memberPickerPlans")),
                    "a click outside does not throw the chosen member away");
            fx(() -> {
                Event.fireEvent(open.panel(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "",
                        KeyCode.ESCAPE, false, false, false, false));
                return null;
            });
            Thread.sleep(200);
            assertNotNull(fx(() -> open.root().lookup("#memberPickerPlans")),
                    "Escape does not throw the chosen member away either");

            M3Button cancel = fx(() -> (M3Button) open.root().lookup("#btnMemberPickerClose"));
            assertNotNull(cancel, "the plan step offers its own way out");
            fx(() -> {
                cancel.activate();
                return null;
            });
            assertNull(fx(() -> open.root().lookup("#memberPickerPanel")),
                    "the plan step's own button closes it");
        } finally {
            fx(() -> {
                open.close();
                return null;
            });
        }
    }

    @Test
    void theSaleStillRunsInTheSameOrderAndWritesOneAgreement() throws Exception {
        Open open = openThePicker();
        try {
            chooseTheMember(open);
            Node row = fx(() -> open.root().lookup("#planRowMONTHLY"));
            assertNotNull(row, "the plan step lists the plans");

            fx(() -> {
                Event.fireEvent(row, new MouseEvent(MouseEvent.MOUSE_CLICKED, 5, 5, 5, 5,
                        MouseButton.PRIMARY, 1, false, false, false, false, true, false, false,
                        true, false, false, null));
                return null;
            });

            await(() -> {
                try {
                    return !new MembershipDao()
                            .findByCustomerId(open.member().getId()).isEmpty();
                } catch (Exception notYet) {
                    return false;
                }
            }, "choosing a plan writes the agreement for the chosen member");
            List<Membership> sold = agreementsFor(open.member().getId());
            assertEquals(1, sold.size(), "one sale writes one agreement");
            assertEquals(PlanType.MONTHLY, sold.get(0).getPlan(),
                    "the agreement is the plan the operator picked");

            assertNull(fx(() -> open.root().lookup("#memberPickerPanel")),
                    "the picker closes behind the sale");
            await(() -> open.root().lookup("#saleReceiptPaper") != null,
                    "the sale shows its receipt");
            assertTrue(fx(() -> open.root().lookup("#saleReceiptPaper") != null),
                    "the receipt is on screen");
        } finally {
            fx(() -> {
                open.close();
                return null;
            });
        }
    }

    private static List<Membership> agreementsFor(int customerId) throws Exception {
        return new MembershipDao().findByCustomerId(customerId);
    }

    private static void chooseTheMember(Open open) throws Exception {
        fx(() -> {
            @SuppressWarnings("unchecked")
            ListView<Customer> results =
                    (ListView<Customer>) open.root().lookup("#memberPickerResults");
            assertNotNull(results, "the member step lists the members");
            results.getSelectionModel().select(0);
            return null;
        });
        M3Button choose = fx(() -> (M3Button) open.root().lookup("#btnMemberPickerChoose"));
        assertNotNull(choose, "the member step has its primary button");
        fx(() -> {
            choose.activate();
            return null;
        });
        Thread.sleep(200);
    }
}
