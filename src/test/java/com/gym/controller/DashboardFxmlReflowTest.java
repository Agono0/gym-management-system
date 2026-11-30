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

/** The FXML-loaded dashboard keeps its width-class reflow: wide uses rows, compact stacks. */
class DashboardFxmlReflowTest {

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
    void reflowsBetweenWideRowsAndCompactStacks() throws Exception {
        Stage[] stage = new Stage[1];
        DashboardController[] dash = new DashboardController[1];
        fx(() -> {
            dash[0] = new DashboardController();
            stage[0] = new Stage();
            stage[0].setScene(new Scene(dash[0].getRoot(), 1400, 900));
            stage[0].show();
            return null;
        });
        // Data.loadAsync swaps the content host to a loading state while the database loads;
        // wait for the bento grid to be mounted again (slow on CI) instead of a fixed sleep.
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        Node found = null;
        while (found == null && System.nanoTime() < deadline) {
            Thread.sleep(100);
            found = fx(() -> dash[0].getRoot().lookup("#bentoGrid"));
        }
        final Node root = found;
        assertNotNull(root, "bentoGrid is the FXML fx:id");
        assertEquals("kpiRow", fx(() -> ((javafx.scene.layout.VBox) root).getChildren().get(1).getId()));
        fx(() -> {
            stage[0].setWidth(620);
            return null;
        });
        await(() -> ((javafx.scene.layout.VBox) root).getChildren().get(1) instanceof javafx.scene.layout.GridPane,
                "compact KPI cards form a 2x2 grid");
        fx(() -> {
            stage[0].setWidth(1400);
            return null;
        });
        await(() -> ((javafx.scene.layout.VBox) root).getChildren().get(1) instanceof javafx.scene.layout.HBox,
                "wide KPI cards return to the row");
        fx(() -> {
            stage[0].hide();
            return null;
        });
    }
}
