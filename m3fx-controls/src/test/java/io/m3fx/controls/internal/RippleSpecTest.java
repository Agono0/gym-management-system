package io.m3fx.controls.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.RadialGradient;
import javafx.scene.shape.Circle;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The press ripple follows the Material Web v2.5.0 ripple timings ({@code ripple.ts},
 * {@code _ripple.scss}): pressed-opacity ink, 225ms minimum hold before the fade-out, 375ms linear
 * fade-out, initial diameter 0.2 of the largest dimension.
 */
class RippleSpecTest {

    @BeforeAll
    static void startToolkit() throws Exception {
        CompletableFuture<Void> started = new CompletableFuture<>();
        try {
            Platform.startup(() -> started.complete(null));
        } catch (IllegalStateException alreadyRunning) {
            started.complete(null);
        }
        started.get(30, TimeUnit.SECONDS);
        Platform.setImplicitExit(false);
    }

    private static <T> T fx(Supplier<T> action) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(action.get());
            } catch (Throwable t) {
                result.completeExceptionally(t);
            }
        });
        return result.get(10, TimeUnit.SECONDS);
    }

    private static MouseEvent mouse(javafx.event.EventType<MouseEvent> type, double x, double y) {
        return new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, 1, false, false, false, false,
                type == MouseEvent.MOUSE_PRESSED, false, false, true, false, false, null);
    }

    @Test
    void constantsMatchMaterialWebRipple() {
        assertEquals(450, Ripple.GROW_MS);
        assertEquals(105, Ripple.FADE_IN_MS);
        assertEquals(375, Ripple.FADE_OUT_MS);
        assertEquals(225, Ripple.MINIMUM_PRESS_MS);
        assertEquals(0.2, Ripple.INITIAL_ORIGIN_SCALE, 1e-9);
    }

    @Test
    void earlyReleaseHoldsTheInkThenFadesLinearlyAndCleansUp() throws Exception {
        Pane layer = new Pane();
        StackPane target = new StackPane(layer);
        target.setPrefSize(200, 100);
        fx(() -> {
            Scene scene = new Scene(target, 200, 100);
            layer.resize(200, 100);
            Ripple.attach(target, layer, () -> Color.BLACK);
            return scene;
        });

        fx(() -> {
            target.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, 100, 50));
            return null;
        });
        Circle circle = fx(() -> (Circle) layer.getChildren().get(0));
        // Initial diameter is 0.2 of the largest dimension (200px): radius 20px.
        assertEquals(20.0, fx(circle::getRadius), 1.0);
        // Ink alpha is the pressed state-layer opacity, carried by the gradient's opaque stops.
        RadialGradient ink = fx(() -> (RadialGradient) circle.getFill());
        assertEquals(0.10, fx(() -> ink.getStops().get(0).getColor().getOpacity()), 1e-6);
        // Soft edge: fully opaque through the body, transparent at the rim, so the ink fades out
        // instead of ending on a hard circle.
        assertEquals(
                0.10,
                fx(() -> ink.getStops().get(ink.getStops().size() - 2).getColor().getOpacity()),
                1e-6);
        assertEquals(
                0.0,
                fx(() -> ink.getStops().get(ink.getStops().size() - 1).getColor().getOpacity()),
                1e-6,
                "the rim fades to nothing");

        fx(() -> {
            target.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, 100, 50));
            return null;
        });
        Thread.sleep(150);
        // Released at ~0ms, but the minimum hold (225ms) has not elapsed: still fully opaque,
        // fade-out not started yet.
        assertEquals(1.0, fx(circle::getOpacity), 0.01, "ink is held for the 225ms minimum press");
        assertTrue(fx(() -> layer.getChildren().contains(circle)));

        // Fade-out starts at ~225ms and lasts 375ms: gone by ~600ms (+ margin for a slow CI).
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (fx(() -> layer.getChildren().contains(circle)) && System.nanoTime() < deadline) {
            Thread.sleep(50);
        }
        assertTrue(!fx(() -> layer.getChildren().contains(circle)), "ripple removes itself after the fade");
    }
}
