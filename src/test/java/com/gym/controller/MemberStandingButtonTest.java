package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The standing button carries an action in its label, so it must never be offered before its
 * standing is known.
 *
 * <p>The id used to be set inside the standing lookup's callback, which meant the control did not
 * exist under its selector until a background read returned, and until then it showed the FXML
 * default: "Suspend member" on a member who was already suspended. This test pins the two halves
 * of the fix: the control resolves by selector from the first pulse, and it stays disabled until
 * the standing lands and label and action are set together.
 */
class MemberStandingButtonTest {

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
    void theButtonResolvesAndStaysDisabledUntilTheStandingLands() throws Exception {
        ScreenController controller = fx(() -> Screen.byKey("customer-profile").create());
        Parent root = controller.getRoot();
        Stage stage = fx(() -> {
            Stage window = new Stage();
            window.setScene(new Scene(root, 1010, 820));
            window.show();
            return window;
        });
        try {
            // Before any member is opened: the selector resolves, and the control offers nothing.
            Node button = fx(() -> root.lookup("#btnMemberStanding"));
            assertNotNull(button, "the standing button does not resolve by id before the load");
            assertTrue(button.isDisabled(),
                    "the standing button offers an action before its standing is known");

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

            Node loaded = fx(() -> root.lookup("#btnMemberStanding"));
            assertNotNull(loaded, "the standing button lost its id after the load");
            var m3 = (io.m3fx.controls.button.M3Button) loaded;
            // The invariant the fix buys: the control is never enabled without an action, so a
            // press can only ever run a standing that was actually read.
            assertTrue(m3.isDisabled() || m3.getOnAction() != null,
                    "the standing button is enabled with no action to run");
            if (m3.getOnAction() != null) {
                assertFalse(m3.getText() == null || m3.getText().isBlank(),
                        "the standing button has an action but no label");
                boolean allowed =
                        com.gym.security.Permissions.allows(com.gym.model.Permission.CUSTOMER_WRITE);
                assertEquals(!allowed, m3.isDisabled(),
                        "the button's enabled state does not match the permission matrix");
            }
        } finally {
            fx(() -> {
                stage.hide();
                return null;
            });
        }
    }
}
