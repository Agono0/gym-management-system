package io.m3fx.controls.overlay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javafx.application.Platform;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Verifies the anchored-panel behavior: the panel tracks its anchor while shown (window moves
 * and resizes recompute the translation), the reposition watchers attach on show and detach on
 * hide, and dismissal runs exactly once.
 */
class OverlayLayerTest {

    @BeforeAll
    static void initFx() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException e) {
            latch.countDown();
        }
        assertTrue(latch.await(5, TimeUnit.SECONDS), "JavaFX Platform failed to initialize");
        // Closing the last test stage must not shut the toolkit down for the tests that follow
        // (implicit exit made later FX tasks in this JVM time out, depending on test order).
        Platform.setImplicitExit(false);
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
        assertTrue(latch.await(10, TimeUnit.SECONDS), "FX task timed out");
        if (error[0] != null) {
            throw error[0];
        }
    }

    /** Polls the stage position until it stops changing for several consecutive reads. */
    private static double[] awaitStablePosition(Stage stage) throws Throwable {
        double[] last = {Double.NaN, Double.NaN};
        int stable = 0;
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (stable < 5 && System.nanoTime() < deadline) {
            double[] now = new double[2];
            runOnFx(() -> {
                now[0] = stage.getX();
                now[1] = stage.getY();
            });
            if (now[0] == last[0] && now[1] == last[1]) {
                stable++;
            } else {
                stable = 0;
                last = now;
            }
            Thread.sleep(60);
        }
        return last;
    }

    @Test
    void anchoredPanelFollowsWindowMovement() throws Throwable {
        AtomicReference<Stage> stageRef = new AtomicReference<>();
        try {
            AtomicReference<Rectangle> anchorRef = new AtomicReference<>();
            AtomicReference<Region> panelRef = new AtomicReference<>();
            AtomicReference<OverlayLayer> layerRef = new AtomicReference<>();
            AtomicReference<Double> translateBefore = new AtomicReference<>();
            AtomicReference<Double> translateBeforeX = new AtomicReference<>();
            runOnFx(() -> {
                OverlayLayer layer = new OverlayLayer();
                Rectangle anchor = new Rectangle(120, 32);
                StackPane root = new StackPane(layer, anchor);
                root.setPadding(new javafx.geometry.Insets(40));
                Scene scene = new Scene(root, 420, 300);
                Stage stage = new Stage();
                stage.setScene(scene);
                stage.show();
                assertTrue(stage.isShowing(), "the test stage must be visible for screen math");
                stageRef.set(stage);

                Region panel = new Region();
                panel.setPrefSize(120, 20);
                panel.setStyle("-fx-background-color: #123456;");
                layer.showAnchored(anchor, panel, null);
                assertTrue(layer.anchoredPanelIsWatched(), "watchers attach while shown");

                anchorRef.set(anchor);
                panelRef.set(panel);
                layerRef.set(layer);
            });
            // A real window manager (openbox on CI) may place or re-place the window after
            // show(); wait for the position to settle, then take the baseline.
            double[] settled = awaitStablePosition(stageRef.get());
            runOnFx(() -> {
                translateBefore.set(panelRef.get().getTranslateY());
                translateBeforeX.set(panelRef.get().getTranslateX());
            });
            runOnFx(() -> {
                Stage stage = stageRef.get();
                stage.setX(settled[0] + 120);
                stage.setY(settled[1] + 60);
            });
            // The window manager may grant the move late, or adjust it. Wait for it to settle,
            // then assert the panel followed the move that actually happened.
            double[] moved = awaitStablePosition(stageRef.get());
            assertTrue(Math.abs(moved[0] - settled[0]) > 0 || Math.abs(moved[1] - settled[1]) > 0,
                    "the window manager moved the stage");
            // Two valid outcomes, polled until one holds (node screen coordinates and the layer's
            // reposition settle a few pulses after the window moved, and a window manager can
            // re-place the window after the baseline was taken):
            //  (a) the panel translation followed the window move by exactly the move delta, or
            //  (b) the layer re-anchored: the panel sits directly below its anchor on screen.
            double dx = moved[0] - settled[0];
            double dy = moved[1] - settled[1];
            double[] delta = new double[2];
            double[] off = new double[2];
            boolean ok = false;
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            do {
                runOnFx(() -> {
                    delta[0] = panelRef.get().getTranslateX() - translateBeforeX.get() - dx;
                    delta[1] = panelRef.get().getTranslateY() - translateBefore.get() - dy;
                    javafx.geometry.Bounds a = anchorRef.get().localToScreen(anchorRef.get().getBoundsInLocal());
                    javafx.geometry.Bounds p = panelRef.get().localToScreen(panelRef.get().getBoundsInLocal());
                    off[0] = p.getMinX() - a.getMinX();
                    off[1] = p.getMinY() - (a.getMinY() + a.getHeight() + 4);
                });
                ok = (Math.abs(delta[0]) <= 0.5 && Math.abs(delta[1]) <= 0.5)
                        || (Math.abs(off[0]) <= 0.5 && Math.abs(off[1]) <= 0.5);
                if (ok) {
                    break;
                }
                Thread.sleep(60);
            } while (System.nanoTime() < deadline);
            assertTrue(ok, "panel follows the window move (stage moved by " + dx + "," + dy
                    + "; translation error " + delta[0] + "," + delta[1]
                    + "; offset from anchor slot " + off[0] + "," + off[1] + ")");
        } finally {
            // A failed assertion must not leave the stage open: the FX thread would keep the
            // test JVM alive and hang Gradle.
            try {
                runOnFx(() -> {
                    if (stageRef.get() != null) {
                        stageRef.get().hide();
                    }
                });
            } catch (Throwable cleanupFailure) {
                // best effort
            }
        }
    }

    @Test
    void watchersAttachOnShowAndDetachOnHide() throws Throwable {
        runOnFx(() -> {
            OverlayLayer layer = new OverlayLayer();
            Rectangle anchor = new Rectangle(120, 32);
            new Scene(new Group(layer, anchor));
            assertFalse(layer.anchoredPanelIsWatched(), "nothing watched before show");

            Region panel = new Region();
            layer.showAnchored(anchor, panel, null);
            assertTrue(layer.anchoredPanelIsWatched(), "watchers attach on show");

            layer.hideAnchored();
            assertFalse(layer.anchoredPanelIsWatched(), "watchers detach on hide");
        });
    }

    @Test
    void anchoredDismissRunsExactlyOnceWhoeverDismisses() throws Throwable {
        runOnFx(() -> {
            OverlayLayer layer = new OverlayLayer();
            Rectangle anchor = new Rectangle(120, 32);
            new Scene(new Group(layer, anchor));
            int[] calls = {0};
            Region panel = new Region();
            layer.showAnchored(anchor, panel, () -> calls[0]++);
            layer.hideAnchored();
            layer.hideAnchored();
            assertEquals(1, calls[0], "hideAnchored is idempotent");
        });
    }
}
