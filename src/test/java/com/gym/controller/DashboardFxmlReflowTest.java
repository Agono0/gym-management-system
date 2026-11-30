package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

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
        Thread.sleep(600);
        Node root = fx(() -> dash[0].getRoot().lookup("#bentoGrid"));
        assertNotNull(root, "bentoGrid is the FXML fx:id");
        assertEquals("kpiRow", fx(() -> ((javafx.scene.layout.VBox) root).getChildren().get(1).getId()));
        fx(() -> {
            stage[0].setWidth(620);
            return null;
        });
        Thread.sleep(800);
        Node kpi = fx(() -> ((javafx.scene.layout.VBox) root).getChildren().get(1));
        assertEquals(javafx.scene.layout.GridPane.class, kpi.getClass(), "compact KPI cards form a 2x2 grid");
        fx(() -> {
            stage[0].setWidth(1400);
            return null;
        });
        Thread.sleep(800);
        assertSame(javafx.scene.layout.HBox.class,
                fx(() -> ((javafx.scene.layout.VBox) root).getChildren().get(1).getClass()),
                "wide KPI cards return to the row");
        fx(() -> {
            stage[0].hide();
            return null;
        });
    }
}
