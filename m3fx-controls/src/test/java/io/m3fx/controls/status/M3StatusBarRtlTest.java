package io.m3fx.controls.status;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.geometry.NodeOrientation;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class M3StatusBarRtlTest {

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

    private static double sceneMinX(javafx.scene.Node node) {
        return node.localToScene(node.getBoundsInLocal()).getMinX();
    }

    private static M3StatusStrip laidOutStrip(NodeOrientation orientation) {
        M3StatusStrip strip = new M3StatusStrip();
        strip.setMessage(orientation == NodeOrientation.RIGHT_TO_LEFT ? "تم حفظ العضو" : "Member saved");
        strip.setActionText(orientation == NodeOrientation.RIGHT_TO_LEFT ? "تراجع" : "Undo");
        strip.setNodeOrientation(orientation);
        StackPane root = new StackPane(strip);
        new Scene(root, 640, 96);
        root.applyCss();
        root.layout();
        return strip;
    }

    @Test
    void inRtlTheMessageStartsAtTheRightAndTheControlsFollowToTheLeft() {
        fx(() -> {
            M3StatusStrip strip = laidOutStrip(NodeOrientation.RIGHT_TO_LEFT);
            double message = sceneMinX(strip.messageLabelForTesting());
            double action = sceneMinX(strip.actionButtonForTesting());
            double close = sceneMinX(strip.dismissButtonForTesting());
            assertEquals(NodeOrientation.RIGHT_TO_LEFT, strip.getEffectiveNodeOrientation(),
                    "the strip mirrors with the screen");
            assertTrue(message > action,
                    "in RTL the message sits to the right of the action: message=" + message
                            + " action=" + action);
            assertTrue(action > close,
                    "in RTL the dismiss button is left of the action: action=" + action
                            + " close=" + close);
            return null;
        });
    }

    @Test
    void inLtrTheMessageStartsAtTheLeft() {
        fx(() -> {
            M3StatusStrip strip = laidOutStrip(NodeOrientation.LEFT_TO_RIGHT);
            double message = sceneMinX(strip.messageLabelForTesting());
            double action = sceneMinX(strip.actionButtonForTesting());
            double close = sceneMinX(strip.dismissButtonForTesting());
            assertTrue(message < action,
                    "in LTR the message sits left of the action: message=" + message
                            + " action=" + action);
            assertTrue(action < close,
                    "in LTR the dismiss button is right of the action: action=" + action
                            + " close=" + close);
            return null;
        });
    }
}
