package io.m3fx.controls.css;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.controls.chip.M3Chip;
import io.m3fx.controls.iconbutton.M3IconButton;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Control;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The focus indicator for icon button and chip is its own node, 5dp outside the container
 * (2dp offset plus a 3dp line), unmanaged so it never changes the control's size.
 */
class FocusRingNodeTest {

    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException ignored) {
            // toolkit already running
        }
    }

    private static void onFx(Runnable action) throws Throwable {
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

    private static Node layOut(Control control, String ringClass) {
        StackPane host = new StackPane(control);
        Scene scene = new Scene(host, 300, 200);
        host.applyCss();
        host.layout();
        Node ring = control.lookup("." + ringClass);
        assertNotNull(ring, ringClass + " node is missing from the skin");
        return ring;
    }

    @Test
    void chipRingSitsFiveDpOutsideAndIsUnmanaged() throws Throwable {
        onFx(() -> {
            M3Chip chip = new M3Chip();
            chip.setText("Chip");
            Node ring = layOut(chip, "m3-chip-focus-ring");
            assertFalse(ring.isManaged(), "ring must not take part in layout");
            assertEquals(-5, ring.getLayoutX(), 0.01);
            assertEquals(-5, ring.getLayoutY(), 0.01);
            assertEquals(chip.getWidth() + 10, ring.getLayoutBounds().getWidth(), 0.01);
            assertEquals(chip.getHeight() + 10, ring.getLayoutBounds().getHeight(), 0.01);
        });
    }

    @Test
    void iconButtonRingSitsFiveDpOutsideTheFortyDpContainer() throws Throwable {
        onFx(() -> {
            M3IconButton button = new M3IconButton();
            Node ring = layOut(button, "m3-icon-button-focus-ring");
            assertFalse(ring.isManaged(), "ring must not grow the 48dp touch target");
            assertEquals(50, ring.getLayoutBounds().getWidth(), 0.01);
            assertEquals(50, ring.getLayoutBounds().getHeight(), 0.01);
            Node bg = button.lookup(".m3-icon-button-bg");
            double ringCx = ring.getBoundsInParent().getCenterX();
            double bgCx = bg.getBoundsInParent().getCenterX();
            assertEquals(bgCx, ringCx, 0.6, "ring is centred on the container");
        });
    }
}
