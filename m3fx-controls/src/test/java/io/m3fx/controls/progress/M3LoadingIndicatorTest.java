package io.m3fx.controls.progress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Morph geometry, sizing and the start/stop contract of the Expressive loading indicator. */
class M3LoadingIndicatorTest {

    @BeforeAll
    static void startToolkit() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException alreadyRunning) {
            latch.countDown();
        }
        assertTrue(latch.await(10, TimeUnit.SECONDS), "JavaFX toolkit must start");
    }

    private static void runOnFx(Runnable action) throws Exception {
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
        assertTrue(latch.await(10, TimeUnit.SECONDS), "FX action must finish");
        if (error[0] != null) {
            throw new AssertionError(error[0]);
        }
    }

    @Test
    void defaultsTo48AndSizesFromTheProperty() throws Exception {
        runOnFx(() -> {
            M3LoadingIndicator indicator = new M3LoadingIndicator();
            assertEquals(48.0, indicator.getSize(), 0.001);
            assertEquals(48.0, indicator.prefWidth(-1), 0.001);
            assertEquals(48.0, indicator.prefHeight(-1), 0.001);
            indicator.setSize(72);
            assertEquals(72.0, indicator.prefWidth(-1), 0.001);
        });
    }

    @Test
    void cornerRadiusMorphsBetweenRoundedSquareAndCircle() {
        double side = 40.0;
        double atStart = M3LoadingIndicator.cornerRadius(0.0, side);
        double atHalf = M3LoadingIndicator.cornerRadius(0.5, side);
        assertEquals(side * 0.18, atStart, 0.001, "phase 0 is the rounded-square corner");
        assertEquals(side * 0.5, atHalf, 0.001, "phase 0.5 is the circular corner");
        // The cycle wraps without a seam: the last frame equals the first.
        assertEquals(atStart, M3LoadingIndicator.cornerRadius(1.0, side), 0.001);
    }

    @Test
    void phaseAdvancesAndWraps() throws Exception {
        runOnFx(() -> {
            M3LoadingIndicator indicator = new M3LoadingIndicator();
            indicator.advance(0.8);
            assertEquals(0.5, indicator.phaseForTesting(), 0.01);
            indicator.advance(0.8);
            assertEquals(0.0, indicator.phaseForTesting(), 0.01, "phase wraps at one full cycle");
            indicator.advance(-1);
            assertEquals(0.0, indicator.phaseForTesting(), 0.01, "negative deltas are ignored");
        });
    }

    @Test
    void startAndStopToggleRunning() throws Exception {
        runOnFx(() -> {
            M3LoadingIndicator indicator = new M3LoadingIndicator();
            assertFalse(indicator.isRunning(), "a detached indicator does not animate");
            indicator.start();
            assertTrue(indicator.isRunning(), "start() runs the morph cycle");
            indicator.start();
            assertTrue(indicator.isRunning(), "start() is idempotent");
            indicator.stop();
            assertFalse(indicator.isRunning(), "stop() ends the cycle");
        });
    }
}
