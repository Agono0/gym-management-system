package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.controls.card.M3Card;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.SplitPane;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Pane;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The Schedule inspector lives in a SplitPane. Collapsed it must not leave a blank pane behind;
 * clicking a session opens it, closing collapses it, and it reopens cleanly with valid dividers.
 */
class ScheduleInspectorTest {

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
        CompletableFuture<T> r = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                r.complete(action.get());
            } catch (Throwable t) {
                r.completeExceptionally(t);
            }
        });
        return r.get(30, TimeUnit.SECONDS);
    }

    private static void await(Supplier<Boolean> condition, String message) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (System.nanoTime() < deadline) {
            if (fx(condition)) {
                return;
            }
            Thread.sleep(100);
        }
        assertTrue(fx(condition), message);
    }

    private static void click(M3Card card) {
        card.fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED, 5, 5, 5, 5, MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null));
    }

    /** Optional visual evidence: set GYM_SHOT_DIR to write a PNG of the stage (dev use only). */
    private static void snapshotIfRequested(Stage stage, String name) throws Exception {
        String dir = System.getenv("GYM_SHOT_DIR");
        if (dir == null || dir.isBlank()) {
            return;
        }
        Thread.sleep(600);
        fx(() -> {
            javafx.scene.image.WritableImage img = stage.getScene().snapshot(null);
            java.awt.image.BufferedImage out = new java.awt.image.BufferedImage(
                    (int) img.getWidth(), (int) img.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < out.getHeight(); y++) {
                for (int x = 0; x < out.getWidth(); x++) {
                    out.setRGB(x, y, img.getPixelReader().getArgb(x, y));
                }
            }
            try {
                javax.imageio.ImageIO.write(out, "png", new java.io.File(dir, name + ".png"));
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
            return null;
        });
    }

    @Test
    void inspectorOpensClosesAndReopensWithoutBlankPane() throws Exception {
        ScheduleController[] schedule = new ScheduleController[1];
        Stage[] stage = new Stage[1];
        fx(() -> {
            schedule[0] = new ScheduleController();
            stage[0] = new Stage();
            Pane host = new Pane() {
                @Override
                protected void layoutChildren() {
                    schedule[0].getRoot().resizeRelocate(0, 0, 1280, 800);
                }
            };
            host.getChildren().add(schedule[0].getRoot());
            Scene scene = new Scene(host, 1280, 800);
            if (System.getenv("GYM_SHOT_DIR") != null) {
                // Evidence runs only: style the scene like the app so the PNG is representative.
                io.m3fx.core.theme.M3Theme theme = io.m3fx.core.theme.M3Theme.fromSeed(
                        com.gym.GymApp.SEED_PURPLE, io.m3fx.core.theme.ThemeVariant.TONAL_SPOT, false);
                io.m3fx.controls.M3Stylesheets.setLatestTheme(theme);
                io.m3fx.controls.M3Stylesheets.applyTo(scene, theme);
            }
            stage[0].setScene(scene);
            stage[0].show();
            return null;
        });
        // The screen builds its week asynchronously (Data.loadAsync), so a lookup taken once,
        // immediately after show(), can return null on a loaded machine. Wait for the node to
        // exist, then take it: waiting for a documented async state is not the same as retrying a
        // failed assertion, and it is what the screen itself does before it renders.
        await(() -> schedule[0].getRoot().lookup("#inspectorSplit") != null,
                "inspectorSplit is in the scene graph");
        await(() -> schedule[0].getRoot().lookup("#agendaGrid") != null,
                "agendaGrid is in the scene graph");
        SplitPane split = fx(() -> (SplitPane) schedule[0].getRoot().lookup("#inspectorSplit"));
        assertNotNull(split, "inspectorSplit is the FXML fx:id");
        GridPane grid = fx(() -> (GridPane) schedule[0].getRoot().lookup("#agendaGrid"));
        assertNotNull(grid, "agendaGrid is the FXML fx:id");
        await(() -> grid.getChildren().stream().anyMatch(n -> n instanceof M3Card),
                "the week renders at least one session card");
        M3Card card = fx(() -> (M3Card) grid.getChildren().stream()
                .filter(n -> n instanceof M3Card).findFirst().orElseThrow());

        assertEquals(2, fx(() -> split.getItems().size()), "collapsed: rail + agenda only");
        assertFalse(fx(() -> schedule[0].getInspectorContainer().isManaged()));

        for (int round = 0; round < 2; round++) {
            fx(() -> {
                click(card);
                return null;
            });
            await(() -> split.getItems().size() == 3, "click opens the inspector (round " + round + ")");
            assertTrue(fx(() -> schedule[0].getInspectorContainer().isVisible()));
            snapshotIfRequested(stage[0], "schedule_inspector_open_round" + round);
            double[] d = fx(() -> split.getDividerPositions());
            assertEquals(2, d.length);
            assertTrue(d[0] > 0 && d[0] < d[1] && d[1] < 1, "dividers stay ordered inside (0,1)");

            fx(() -> {
                schedule[0].onCloseInspector();
                return null;
            });
            await(() -> split.getItems().size() == 2, "close collapses it (round " + round + ")");
            assertFalse(fx(() -> schedule[0].getInspectorContainer().isVisible()));
        }
        fx(() -> {
            stage[0].close();
            return null;
        });
    }
}
