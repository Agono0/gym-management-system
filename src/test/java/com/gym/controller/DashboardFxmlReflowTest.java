package com.gym.controller;

import static org.junit.jupiter.api.Assertions.assertFalse;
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
        javafx.scene.layout.Pane[] host = new javafx.scene.layout.Pane[1];
        double[] width = {1400};
        DashboardController[] dash = new DashboardController[1];
        fx(() -> {
            dash[0] = new DashboardController();
            stage[0] = new Stage();
            host[0] = new javafx.scene.layout.Pane() {
                @Override
                protected void layoutChildren() {
                    dash[0].getRoot().resizeRelocate(0, 0, width[0], 900);
                }
            };
            host[0].getChildren().add(dash[0].getRoot());
            stage[0].setScene(new Scene(host[0], 1000, 900));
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
        await(() -> "kpiRow".equals(((javafx.scene.layout.VBox) root).getChildren().get(1).getId()),
                "wide layout starts with the KPI row");
        fx(() -> {
            width[0] = 620;
            host[0].requestLayout();
            return null;
        });
        await(() -> ((javafx.scene.layout.VBox) root).getChildren().get(1) instanceof javafx.scene.layout.GridPane,
                "compact KPI cards form a 2x2 grid");
        fx(() -> {
            width[0] = 1400;
            host[0].requestLayout();
            return null;
        });
        await(() -> ((javafx.scene.layout.VBox) root).getChildren().get(1) instanceof javafx.scene.layout.HBox,
                "wide KPI cards return to the row");
        fx(() -> {
            stage[0].hide();
            return null;
        });
    }

    /**
     * Nothing above the page may take a click.
     *
     * <p>The dashboard root is a StackPane, and its compact layout containers (heroColumn,
     * kpiGrid, vizStack, diagnosticsStack) live there as empty siblings of the content host. A
     * StackPane stretches a resizable child to its own size, so an empty VBox left in the stack
     * covered the whole page and swallowed every click on it - the defect reported as "the whole
     * dashboard is unclickable", the same class as the #189 snackbar layer. This walks the layers
     * above the content host and fails if any of them can take a pick, in the wide layout and
     * again after a compact round trip (which is what manages and unmanages the containers).
     */
    @Test
    void noLayerAboveThePageTakesAClick() throws Exception {
        Stage[] stage = new Stage[1];
        javafx.scene.layout.Pane[] host = new javafx.scene.layout.Pane[1];
        double[] width = {1400};
        DashboardController[] dash = new DashboardController[1];
        fx(() -> {
            dash[0] = new DashboardController();
            stage[0] = new Stage();
            host[0] = new javafx.scene.layout.Pane() {
                @Override
                protected void layoutChildren() {
                    dash[0].getRoot().resizeRelocate(0, 0, width[0], 900);
                }
            };
            host[0].getChildren().add(dash[0].getRoot());
            stage[0].setScene(new Scene(host[0], 1000, 900));
            stage[0].show();
            return null;
        });
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        Node found = null;
        while (found == null && System.nanoTime() < deadline) {
            Thread.sleep(100);
            found = fx(() -> dash[0].getRoot().lookup("#bentoGrid"));
        }
        assertNotNull(found, "bentoGrid is the FXML fx:id");
        // The lookup result is assigned in the poll loop above, so it is not effectively final:
        // the assertions below run on a copy, which is final.
        final Node grid = found;
        await(() -> "kpiRow".equals(((javafx.scene.layout.VBox) grid).getChildren().get(1).getId()),
                "wide layout starts with the KPI row");
        fx(() -> {
            assertLayersAboveThePageAreTransparent(dash[0]);
            width[0] = 620;
            host[0].requestLayout();
            return null;
        });
        await(() -> ((javafx.scene.layout.VBox) grid).getChildren().get(1) instanceof javafx.scene.layout.GridPane,
                "compact KPI cards form a 2x2 grid");
        fx(() -> {
            width[0] = 1400;
            host[0].requestLayout();
            return null;
        });
        await(() -> ((javafx.scene.layout.VBox) grid).getChildren().get(1) instanceof javafx.scene.layout.HBox,
                "wide KPI cards return to the row");
        fx(() -> {
            assertLayersAboveThePageAreTransparent(dash[0]);
            stage[0].hide();
            return null;
        });
    }

    /** Fails if any visible, managed layer above the content host can take a mouse pick. */
    private static void assertLayersAboveThePageAreTransparent(DashboardController dashboard) {
        javafx.scene.layout.StackPane root = (javafx.scene.layout.StackPane) dashboard.getRoot();
        Node contentHost = root.lookup("#contentHost");
        assertNotNull(contentHost, "contentHost is the FXML fx:id");
        int contentIndex = root.getChildren().indexOf(contentHost);
        for (Node layer : root.getChildren().subList(contentIndex + 1, root.getChildren().size())) {
            if (!layer.isVisible() || !layer.isManaged()) {
                continue;
            }
            boolean takesPicks = !layer.isMouseTransparent()
                    && (!(layer instanceof javafx.scene.layout.Region region) || region.isPickOnBounds())
                    && layer.getBoundsInParent().getWidth() > 0
                    && layer.getBoundsInParent().getHeight() > 0;
            assertFalse(takesPicks, "a layer above the page takes clicks: "
                    + layer.getClass().getSimpleName() + " id=" + layer.getId()
                    + " bounds=" + layer.getBoundsInParent());
        }
    }
}
