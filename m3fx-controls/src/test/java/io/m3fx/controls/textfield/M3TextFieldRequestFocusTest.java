package io.m3fx.controls.textfield;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Programmatic focus on the OUTER M3TextField must reach the inner input (caret, floated label),
 * also when the field is not the scene's initial focus owner.
 */
class M3TextFieldRequestFocusTest {

    private static final PseudoClass FLOATED = PseudoClass.getPseudoClass("floated");

    @BeforeAll
    static void initFx() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException e) {
            latch.countDown();
        }
        assertTrue(latch.await(5, TimeUnit.SECONDS), "JavaFX Platform failed to initialize");
    }

    private static void runOnFx(Runnable action) throws Throwable {
        CountDownLatch latch = new CountDownLatch(1);
        Throwable[] error = new Throwable[1];
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable t) {
                error[0] = t;
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(10, TimeUnit.SECONDS), "FX action timed out");
        if (error[0] != null) {
            throw error[0];
        }
    }

    @Test
    void requestFocusOnOuterControlFocusesInnerInputAndFloatsLabel() throws Throwable {
        M3TextField[] field = new M3TextField[1];
        TextField[] other = new TextField[1];
        Stage[] stage = new Stage[1];
        runOnFx(() -> {
            other[0] = new TextField();
            field[0] = new M3TextField();
            field[0].setLabelText("Name");
            stage[0] = new Stage();
            stage[0].setScene(new Scene(new VBox(other[0], field[0]), 320, 200));
            stage[0].show();
            other[0].requestFocus(); // the field is explicitly NOT the focus owner
        });
        try {
            runOnFx(() -> {
                field[0].requestFocus();
            });
            // Scene focus moves on the pulse after the request; wait for it.
            Thread.sleep(300);
            runOnFx(() -> {
                assertSame(field[0].getInput(), stage[0].getScene().getFocusOwner(),
                        "outer requestFocus must delegate to the inner input");
                assertTrue(field[0].getInput().isFocused());
                assertTrue(field[0].getPseudoClassStates().contains(FLOATED),
                        "label must float when the field gets programmatic focus");
            });
        } finally {
            runOnFx(() -> stage[0].hide());
        }
    }
}
