package io.m3fx.controls.status;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.controls.overlay.M3Overlay;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.robot.Robot;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class M3StatusBarInputTest {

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

    private static <T> T fx(Supplier<T> action) {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(action.get());
            } catch (Throwable t) {
                result.completeExceptionally(t);
            }
        });
        try {
            return result.get(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static void waitUntil(Supplier<Boolean> condition, String message) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (Boolean.TRUE.equals(condition.get())) {
                return;
            }
            Thread.sleep(50);
        }
        assertTrue(condition.get(), message);
    }

    private static void click(Robot robot, javafx.scene.Node node) {
        fx(() -> {
            Bounds bounds = node.localToScreen(node.getBoundsInLocal());
            robot.mouseMove(bounds.getCenterX(), bounds.getCenterY());
            robot.mouseClick(MouseButton.PRIMARY);
            return null;
        });
    }

    @Test
    void aVisibleStatusMessageNeverBlocksAClickOnTheScreen() throws Exception {
        AtomicInteger clicks = new AtomicInteger();
        Button[] button = new Button[1];
        M3Overlay[] overlay = new M3Overlay[1];
        Stage[] stage = new Stage[1];
        fx(() -> {
            button[0] = new Button("Save");
            button[0].setPrefSize(160, 48);
            button[0].setOnAction(e -> clicks.incrementAndGet());
            overlay[0] = new M3Overlay();
            StackPane root = new StackPane(button[0], overlay[0]);
            Stage window = new Stage();
            window.setScene(new Scene(root, 900, 600));
            window.show();
            window.toFront();
            stage[0] = window;
            overlay[0].showStatus("Member deleted", "Undo", () -> { });
            return null;
        });
        Thread.sleep(800);

        fx(() -> {
            M3StatusBar bar = M3StatusBar.findIn(overlay[0].getScene());
            assertNotNull(bar, "the overlay found the bar in its scene");
            assertTrue(bar.isShowing(), "the message is on screen");
            assertFalse(bar.isPickOnBounds(),
                    "the bar must not be pick-on-bounds: that is what swallows clicks");
            assertFalse(overlay[0].isPickOnBounds(),
                    "the overlay itself must not be pick-on-bounds");
            assertTrue(bar.getLayoutBounds().getWidth() <= M3StatusBar.FLOATING_MAX_WIDTH + 0.5,
                    "a floating bar is bounded, not stretched to the scene: "
                            + bar.getLayoutBounds());
            assertTrue(bar.getLayoutBounds().getHeight() <= 120,
                    "a floating bar is one row tall: " + bar.getLayoutBounds());
            return null;
        });

        Robot[] robot = new Robot[1];
        fx(() -> {
            robot[0] = new Robot();
            return null;
        });
        click(robot[0], button[0]);
        waitUntil(() -> clicks.get() > 0,
                "the click reaches the button behind the status surface");

        fx(() -> {
            stage[0].hide();
            return null;
        });
    }

    @Test
    void anUnboundedTransientNodeIsBoundedInsteadOfSwallowingClicks() throws Exception {
        AtomicInteger clicks = new AtomicInteger();
        Button[] button = new Button[1];
        M3Overlay[] overlay = new M3Overlay[1];
        Stage[] stage = new Stage[1];
        VBox[] wrapper = new VBox[1];
        fx(() -> {
            button[0] = new Button("Save");
            button[0].setPrefSize(160, 48);
            button[0].setOnAction(e -> clicks.incrementAndGet());
            overlay[0] = new M3Overlay();
            StackPane root = new StackPane(button[0], overlay[0]);
            Stage window = new Stage();
            window.setScene(new Scene(root, 900, 600));
            window.show();
            window.toFront();
            stage[0] = window;
            wrapper[0] = new VBox(new Label("legacy snackbar"));
            overlay[0].getLayer().showTransient(wrapper[0]);
            return null;
        });
        Thread.sleep(800);

        fx(() -> {
            assertFalse(wrapper[0].isPickOnBounds(),
                    "the layer turns pick-on-bounds off on a transient node");
            assertTrue(wrapper[0].getLayoutBounds().getWidth() <= 560.5,
                    "the layer bounds a transient node instead of stretching it to the scene: "
                            + wrapper[0].getLayoutBounds());
            return null;
        });

        Robot[] robot = new Robot[1];
        fx(() -> {
            robot[0] = new Robot();
            return null;
        });
        click(robot[0], button[0]);
        waitUntil(() -> clicks.get() > 0,
                "a transient node cannot swallow a click outside its own bounds");

        fx(() -> {
            stage[0].hide();
            return null;
        });
    }

    @Test
    void anIdleBarIsInvisibleAndZeroHeight() {
        fx(() -> {
            M3StatusBar bar = new M3StatusBar();
            StackPane root = new StackPane(bar);
            new Scene(root, 900, 600);
            assertEquals(0.0, bar.getLayoutBounds().getHeight(), 0.001,
                    "an idle bar holds no space in the layout");
            assertFalse(bar.isVisible(), "an idle bar paints nothing");
            return null;
        });
    }
}
