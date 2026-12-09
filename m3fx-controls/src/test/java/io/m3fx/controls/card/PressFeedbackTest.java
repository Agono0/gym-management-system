package io.m3fx.controls.card;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.fab.M3Fab;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

class PressFeedbackTest {

    private static final String PRESS_SCALE_HANDLERS = "m3fx.press-scale-handlers";

    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
        }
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
        assertTrue(latch.await(5, TimeUnit.SECONDS), "FX task timed out");
        if (error[0] != null) {
            throw error[0];
        }
    }

    private static MouseEvent press() {
        return new MouseEvent(MouseEvent.MOUSE_PRESSED, 4, 4, 4, 4, MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, true, null);
    }

    @Test
    void fabKeepsItsScaleWhenPressed() throws Throwable {
        runOnFx(() -> {
            M3Fab fab = new M3Fab();
            StackPane holder = new StackPane(fab);
            new Scene(holder, 320, 200);
            holder.applyCss();
            holder.layout();

            assertNull(fab.getProperties().get(PRESS_SCALE_HANDLERS),
                    "a FAB must not install a press-scale spring; its pressed feedback is the "
                            + ".m3-fab:pressed state layer");

            Event.fireEvent(fab, press());
            assertEquals(1.0, fab.getScaleX(), 1e-9, "pressing a FAB must not scale it");
            assertEquals(1.0, fab.getScaleY(), 1e-9, "pressing a FAB must not scale it");
        });
    }

    @Test
    void clickableCardKeepsItsScaleWhenPressed() throws Throwable {
        runOnFx(() -> {
            M3Card card = new M3Card();
            card.setContent(new javafx.scene.control.Label("Sessions"));
            card.setClickable(true);
            StackPane holder = new StackPane(card);
            new Scene(holder, 320, 200);
            holder.applyCss();
            holder.layout();

            assertNull(card.getProperties().get(PRESS_SCALE_HANDLERS),
                    "a clickable card must not install a press-scale spring; its pressed "
                            + "feedback is the .m3-card-*:clickable:pressed state layer");

            Event.fireEvent(card, press());
            assertEquals(1.0, card.getScaleX(), 1e-9, "pressing a card must not scale it");
            assertEquals(1.0, card.getScaleY(), 1e-9, "pressing a card must not scale it");
        });
    }

    @Test
    void filledButtonKeepsItsScaleWhenPressed() throws Throwable {
        runOnFx(() -> {
            M3Button button = M3Button.filled("Sign in");
            StackPane holder = new StackPane(button);
            new Scene(holder, 320, 200);
            holder.applyCss();
            holder.layout();

            assertNull(button.getProperties().get(PRESS_SCALE_HANDLERS),
                    "a button must not install a press-scale spring; its pressed feedback is the "
                            + ".m3-button-state layer");

            Event.fireEvent(button, press());
            assertEquals(1.0, button.getScaleX(), 1e-9, "pressing a button must not scale it");
            assertEquals(1.0, button.getScaleY(), 1e-9, "pressing a button must not scale it");
        });
    }
}
