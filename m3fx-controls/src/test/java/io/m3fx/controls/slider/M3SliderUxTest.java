package io.m3fx.controls.slider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javafx.application.Platform;
import io.m3fx.controls.M3Stylesheets;
import io.m3fx.core.theme.M3Theme;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

class M3SliderUxTest {

    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // Toolkit already initialized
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

    private static void press(M3Slider slider, KeyCode code, boolean shift) {
        slider.fireEvent(new KeyEvent(
                KeyEvent.KEY_PRESSED, "", "", code, shift, false, false, false));
    }

    @Test
    void activeTrackFollowsValue() throws Throwable {
        runOnFx(() -> {
            M3Slider slider = new M3Slider(0, 100, 50);
            StackPane root = new StackPane(slider);
            Scene scene = new Scene(root, 320, 80);
            M3Stylesheets.applyTo(scene, M3Theme.baseline(false));
            // Two passes: the first one builds the skin and sizes the handle.
            root.applyCss();
            root.layout();
            root.applyCss();
            root.layout();
            Node track = slider.lookup(".track");
            Node active = slider.lookup(".m3-slider-active-track");
            assertNotNull(track, "stock track node");
            assertNotNull(active, "active track node");
            double full = track.getLayoutBounds().getWidth();
            assertTrue(full > 0, "track has width");
            double half = active.getLayoutBounds().getWidth();
            assertTrue(half > 0.3 * full && half < 0.7 * full,
                    "half value paints about half the track, was " + half + " of " + full);
            slider.setValue(0);
            root.layout();
            // At the minimum the handle's left edge is the start of the run, so the active
            // portion is the handle's own half-width (4dp handle, so 2dp), not zero.
            assertTrue(active.getLayoutBounds().getWidth() <= 4,
                    "no active track past the handle at the minimum, was "
                            + active.getLayoutBounds().getWidth());
            slider.setValue(100);
            root.layout();
            assertTrue(active.getLayoutBounds().getWidth() > 0.9 * full,
                    "full value paints the whole track");
        });
    }

    @Test
    void accessibleTextTracksValue() {
        M3Slider slider = new M3Slider(0, 100, 50);
        assertEquals("Value: 50", slider.getAccessibleText());

        slider.setValue(42.5);
        assertEquals("Value: 42.5", slider.getAccessibleText());

        slider.setAccessibleLabel("Volume");
        assertEquals("Volume: 42.5", slider.getAccessibleText());
    }

    @Test
    void shiftArrowsStepFinelyAndClamp() throws Throwable {
        runOnFx(() -> {
            M3Slider slider = new M3Slider(0, 100, 50);
            new Scene(new StackPane(slider), 200, 60);

            press(slider, KeyCode.RIGHT, true);
            assertEquals(51.0, slider.getValue(), 1e-9, "Shift+Right steps a tenth of the block");

            press(slider, KeyCode.LEFT, true);
            press(slider, KeyCode.LEFT, true);
            assertEquals(49.0, slider.getValue(), 1e-9, "Shift+Left steps back");

            slider.setValue(100);
            press(slider, KeyCode.RIGHT, true);
            assertEquals(100.0, slider.getValue(), 1e-9, "Fine step clamps to max");

            slider.setValue(0);
            press(slider, KeyCode.LEFT, true);
            assertEquals(0.0, slider.getValue(), 1e-9, "Fine step clamps to min");

            assertEquals("Value: 0", slider.getAccessibleText(), "Announced value follows");
        });
    }
}
