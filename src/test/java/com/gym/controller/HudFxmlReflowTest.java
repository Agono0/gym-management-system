package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.gym.ui.Data;
import com.gym.util.DatabaseConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The FXML-loaded live workout HUD keeps its width-class reflow: wide grid, compact stacked columns.
 *
 * <p>The cockpit is only in the content region once a session has loaded — until then that
 * region holds the app's loading, empty or error state — so the test runs against a seeded
 * database, whose CONFIRMED session for tomorrow is the one the HUD picks up.
 */
class HudFxmlReflowTest {

    private static Path tempDir;

    @BeforeAll
    static void bootstrapSeededDatabaseAndToolkit() throws Exception {
        tempDir = Files.createTempDirectory("gym-hud-reflow-test");
        DatabaseConnection.setDbUrl("jdbc:sqlite:"
                + tempDir.resolve("gym.db").toAbsolutePath().toString().replace('\\', '/'));
        Data.ensureReady();

        CompletableFuture<Void> started = new CompletableFuture<>();
        try {
            Platform.setImplicitExit(false);
            Platform.startup(() -> started.complete(null));
        } catch (IllegalStateException alreadyRunning) {
            started.complete(null);
        }
        started.get(30, TimeUnit.SECONDS);
    }

    @AfterAll
    static void releaseDatabase() throws Exception {
        DatabaseConnection.resetDbUrl();
        try (var files = Files.walk(tempDir)) {
            files.sorted(Comparator.reverseOrder()).forEach(file -> file.toFile().delete());
        }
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

    /** The id of the node the content region shows, or "" while an empty/error state owns it. */
    private static String shownId(StackPane content) {
        return content.getChildrenUnmodifiable().isEmpty()
                ? "" : String.valueOf(content.getChildrenUnmodifiable().get(0).getId());
    }

    @Test
    void reflowsBetweenWideGridAndCompactColumns() throws Exception {
        Stage[] stage = new Stage[1];
        Pane[] host = new Pane[1];
        double[] width = {1500};
        LiveWorkoutController[] hud = new LiveWorkoutController[1];
        fx(() -> {
            hud[0] = new LiveWorkoutController();
            stage[0] = new Stage();
            host[0] = new Pane() {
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
        BorderPane shell = fx(() ->
                (BorderPane) hud[0].getRoot().getChildrenUnmodifiable().get(0));
        StackPane content = fx(() -> (StackPane) shell.getCenter());
        assertNotNull(content, "the content region is the FXML contentHost");
        await(() -> "bentoGrid".equals(shownId(content)), "wide layout starts with the grid");
        fx(() -> {
            width[0] = 620;
            host[0].requestLayout();
            return null;
        });
        await(() -> content.getChildrenUnmodifiable().get(0) instanceof VBox
                && shell.getBottom() instanceof FlowPane,
                "compact stacks the telemetry columns and wraps the action dock");
        fx(() -> {
            width[0] = 1500;
            host[0].requestLayout();
            return null;
        });
        await(() -> "bentoGrid".equals(shownId(content))
                && "actionDock".equals(shell.getBottom().getId()), "wide returns to the grid and dock");
        fx(() -> {
            stage[0].hide();
            return null;
        });
    }
}
