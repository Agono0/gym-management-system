package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    @Test
    void reflowsBetweenWideGridAndCompactColumns() throws Exception {
        Stage[] stage = new Stage[1];
        LiveWorkoutController[] hud = new LiveWorkoutController[1];
        fx(() -> {
            hud[0] = new LiveWorkoutController();
            stage[0] = new Stage();
            stage[0].setScene(new Scene(hud[0].getRoot(), 1500, 900));
            stage[0].show();
            return null;
        });
        Thread.sleep(600);
        javafx.scene.layout.BorderPane shell = fx(() ->
                (javafx.scene.layout.BorderPane) hud[0].getRoot().getChildrenUnmodifiable().get(0));
        assertNotNull(shell.getCenter());
        assertEquals("bentoGrid", fx(() -> shell.getCenter().getId()));
        fx(() -> {
            stage[0].setWidth(620);
            return null;
        });
        Thread.sleep(800);
        assertEquals(javafx.scene.layout.VBox.class, fx(() -> shell.getCenter().getClass()),
                "compact stacks the three telemetry columns");
        assertEquals(javafx.scene.layout.FlowPane.class, fx(() -> shell.getBottom().getClass()),
                "compact wraps the action dock");
        fx(() -> {
            stage[0].setWidth(1500);
            return null;
        });
        Thread.sleep(800);
        assertEquals("bentoGrid", fx(() -> shell.getCenter().getId()), "wide returns to the grid");
        assertEquals("actionDock", fx(() -> shell.getBottom().getId()));
        fx(() -> {
            stage[0].hide();
            return null;
        });
    }
}
