package io.m3fx.controls.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.core.token.StateOpacity;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.robot.Robot;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The focus state layer is a keyboard-only indicator: a mouse click focuses a control but leaves
 * the layer at 0, keyboard traversal shows the 10% focus layer. Uses real input through
 * {@link Robot} so the pointer-vs-keyboard focus decision is made by JavaFX itself.
 */
class StateLayerFocusVisibleTest {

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

    private static void waitUntil(Supplier<Boolean> condition, String message) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (fx(condition)) {
                return;
            }
            Thread.sleep(50);
        }
        assertTrue(fx(condition), message);
    }

    @Test
    void mouseClickDoesNotShowTheFocusLayerButKeyboardTraversalDoes() throws Exception {
        Button first = new Button("first");
        Button second = new Button("second");
        Region firstLayer = new Region();
        Region secondLayer = new Region();
        Stage[] stage = new Stage[1];
        fx(() -> {
            StateLayer.bind(first, firstLayer);
            StateLayer.bind(second, secondLayer);
            VBox row = new VBox(20, new StackPane(first, firstLayer), new StackPane(second, secondLayer));
            row.setPrefSize(300, 200);
            Stage st = new Stage();
            st.setScene(new Scene(row, 300, 200));
            st.show();
            st.toFront();
            stage[0] = st;
            return null;
        });
        Thread.sleep(800);
        double[] center = fx(() -> {
            javafx.geometry.Bounds b = first.localToScreen(first.getBoundsInLocal());
            return new double[] {b.getCenterX(), b.getCenterY()};
        });
        Robot[] robot = new Robot[1];
        fx(() -> {
            robot[0] = new Robot();
            robot[0].mouseMove(center[0], center[1]);
            robot[0].mouseClick(MouseButton.PRIMARY);
            return null;
        });
        waitUntil(first::isFocused, "the click focuses the button");
        // Move the pointer away so hover does not mask the focus layer, then let any fade finish.
        fx(() -> {
            robot[0].mouseMove(center[0] + 400, center[1] + 400);
            return null;
        });
        Thread.sleep(700);
        assertEquals(false, fx(first::isFocusVisible), "pointer focus is not focus-visible");
        assertEquals(0.0, fx(firstLayer::getOpacity), 1e-6, "no focus layer after a mouse click");

        // Keyboard traversal away and back: the focus layer appears.
        fx(() -> {
            robot[0].keyType(KeyCode.TAB);
            return null;
        });
        waitUntil(second::isFocused, "TAB moves focus to the second button");
        fx(() -> {
            robot[0].keyPress(KeyCode.SHIFT);
            robot[0].keyType(KeyCode.TAB);
            robot[0].keyRelease(KeyCode.SHIFT);
            return null;
        });
        waitUntil(first::isFocused, "SHIFT+TAB returns focus to the first button");
        Thread.sleep(700);
        assertTrue(fx(first::isFocusVisible), "keyboard traversal is focus-visible");
        assertEquals(StateOpacity.FOCUS, fx(firstLayer::getOpacity), 1e-6,
                "the 10% focus layer shows for keyboard focus");
        fx(() -> {
            stage[0].hide();
            return null;
        });
    }
}
