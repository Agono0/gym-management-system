package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.ui.I18n;
import io.m3fx.controls.button.M3Button;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The standing button says which of the three actions it will run for the member on screen.
 *
 * <p>It is the only control on the profile whose label is decided after the member loads, and the
 * label is what a capture or a person reads to know whether the click suspends, unsuspends or
 * reinstates. A button that reads nothing tells nobody anything, so this opens a real member in a
 * real window and reads the control.
 */
class CustomerProfileStandingTest {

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

    @Test
    void theStandingButtonNamesTheActionItWillRun() throws Exception {
        ScreenController controller = fx(() -> Screen.byKey("customer-profile").create());
        Parent root = controller.getRoot();
        Stage stage = fx(() -> {
            Stage window = new Stage();
            window.setScene(new Scene(root, 1010, 820));
            window.show();
            return window;
        });
        try {
            fx(() -> {
                ((CustomerProfileController) controller).showMember("Mona Adel", "M-0001");
                return null;
            });
            for (int pulse = 0; pulse < 40; pulse++) {
                Thread.sleep(50);
                fx(() -> {
                    root.applyCss();
                    root.layout();
                    return null;
                });
            }
            M3Button button = fx(() -> (M3Button) root.lookup("#btnMemberStanding"));
            assertNotNull(button, "the standing button is on screen");
            assertTrue(button.isVisible() && !button.isDisabled(),
                    "an operator may suspend the seeded member");
            // The seeded member this test opens is active, so the button offers to suspend them.
            assertEquals(I18n.tr("profile.action.suspend"), button.getText(),
                    "the standing button names the action it will run, it reads: "
                            + button.getText());
        } finally {
            fx(() -> {
                stage.hide();
                return null;
            });
        }
    }
}
