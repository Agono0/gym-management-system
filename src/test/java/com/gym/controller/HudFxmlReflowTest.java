package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The FXML-loaded live workout HUD keeps its width-class reflow: wide grid, compact stacked columns. */
class HudFxmlReflowTest {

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
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (System.nanoTime() < deadline) {
            if (fx(condition)) {
                return;
            }
            Thread.sleep(100);
        }
        org.junit.jupiter.api.Assertions.assertTrue(fx(condition), message);
    }

    @Test
    void reflowsBetweenWideGridAndCompactColumns() throws Exception {
        Stage[] stage = new Stage[1];
        javafx.scene.layout.Pane[] host = new javafx.scene.layout.Pane[1];
        double[] width = {1500};
        LiveWorkoutController[] hud = new LiveWorkoutController[1];
        fx(() -> {
            hud[0] = new LiveWorkoutController();
            stage[0] = new Stage();
            host[0] = new javafx.scene.layout.Pane() {
                @Override
                protected void layoutChildren() {
                    hud[0].getRoot().resizeRelocate(0, 0, width[0], 900);
                }
            };
            host[0].getChildren().add(hud[0].getRoot());
            stage[0].setScene(new Scene(host[0], 1000, 900));
            stage[0].show();
            return null;
        });
        Thread.sleep(600);
        javafx.scene.layout.BorderPane shell = fx(() ->
                (javafx.scene.layout.BorderPane) hud[0].getRoot().getChildrenUnmodifiable().get(0));
        assertNotNull(shell.getCenter());
        await(() -> "bentoGrid".equals(shell.getCenter().getId()), "wide layout starts with the grid");
        fx(() -> {
            width[0] = 620;
            host[0].requestLayout();
            return null;
        });
        await(() -> shell.getCenter() instanceof javafx.scene.layout.VBox
                && shell.getBottom() instanceof javafx.scene.layout.FlowPane,
                "compact stacks the telemetry columns and wraps the action dock");
        fx(() -> {
            width[0] = 1500;
            host[0].requestLayout();
            return null;
        });
        await(() -> "bentoGrid".equals(shell.getCenter().getId())
                && "actionDock".equals(shell.getBottom().getId()), "wide returns to the grid and dock");
        fx(() -> {
            stage[0].hide();
            return null;
        });
    }
}
