package io.m3fx.controls.glass;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Fallback when the backdrop snapshot cannot be taken: a capture that is refused (over the
 * 4096px snapshot cap) must drop the previous backdrop instead of leaving a stale, wrongly
 * sized image on screen.
 */
class GlassBackdropFallbackTest {

    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // Toolkit already initialized
        }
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
        assertTrue(latch.await(30, TimeUnit.SECONDS), "FX task timed out");
        if (error[0] != null) {
            throw error[0];
        }
    }

    @Test
    void refusedOversizedCaptureDropsTheStaleBackdrop() throws Throwable {
        Stage[] stage = new Stage[1];
        M3GlassPane[] pane = new M3GlassPane[1];
        runOnFx(() -> {
            StackPane root = new StackPane();
            root.getStyleClass().add("glass-backdrop");
            Region backdrop = new Region();
            backdrop.setBackground(new Background(new BackgroundFill(
                    Color.web("#203040"), CornerRadii.EMPTY, null)));
            pane[0] = new M3GlassPane();
            pane[0].setPrefSize(200, 120);
            pane[0].setMaxSize(200, 120);
            root.getChildren().addAll(backdrop, pane[0]);
            stage[0] = new Stage();
            stage[0].setScene(new Scene(root, 400, 300));
            stage[0].show();
        });
        try {
            GlassPaneSkin[] skin = new GlassPaneSkin[1];
            WritableImage[] image = new WritableImage[1];
            long deadline = System.nanoTime() + 10_000_000_000L;
            while (image[0] == null && System.nanoTime() < deadline) {
                Thread.sleep(20);
                runOnFx(() -> {
                    skin[0] = (GlassPaneSkin) pane[0].getSkin();
                    image[0] = skin[0] == null ? null : skin[0].backdropImageForTesting();
                });
            }
            assertNotNull(image[0], "a normal capture happens first");

            // Refraction so large that the padded capture exceeds the snapshot cap.
            runOnFx(() -> pane[0].setRefraction(100.0));
            boolean dropped = false;
            deadline = System.nanoTime() + 10_000_000_000L;
            while (!dropped && System.nanoTime() < deadline) {
                Thread.sleep(20);
                WritableImage[] now = new WritableImage[1];
                runOnFx(() -> now[0] = skin[0].backdropImageForTesting());
                dropped = now[0] == null;
            }
            assertTrue(dropped, "an oversized (refused) capture must not leave the stale image");
            assertNull(skin[0].backdropImageForTesting());
        } finally {
            runOnFx(() -> {
                stage[0].hide();
                stage[0].close();
            });
        }
    }
}
