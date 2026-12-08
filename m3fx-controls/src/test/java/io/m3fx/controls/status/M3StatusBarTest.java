package io.m3fx.controls.status;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import javafx.animation.Animation;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The status bar's behaviour: one message at a time with a FIFO queue, an auto-dismiss countdown
 * that pauses while the pointer rests on the strip, a hard display cap, a single optional action
 * and a manual dismiss. Also the two layout facts the component exists for: it holds no space
 * while idle, and it never asks for focus.
 */
class M3StatusBarTest {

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

    private static void runOnFx(Runnable action) {
        fx(() -> {
            action.run();
            return null;
        });
    }

    /** A bar in a scene, the way a standalone screen hosts one. */
    private static M3StatusBar barInScene() {
        M3StatusBar bar = new M3StatusBar();
        StackPane root = new StackPane(bar);
        new Scene(root, 800, 600);
        return bar;
    }

    private static MouseEvent hover(javafx.event.EventType<MouseEvent> type) {
        return new MouseEvent(type, 0, 0, 0, 0, MouseButton.NONE, 0, false, false, false, false,
                false, false, false, false, false, false, null);
    }

    @Test
    void aMessageAppearsAndDismissesItself() throws Exception {
        M3StatusBar[] bar = new M3StatusBar[1];
        runOnFx(() -> {
            bar[0] = barInScene();
            bar[0].show("Member saved");
            M3StatusStrip strip = bar[0].currentStripForTesting();
            assertNotNull(strip, "the message is on screen");
            assertEquals("Member saved", strip.getMessage());
            assertEquals(M3StatusStrip.Variant.INFO, strip.getVariant(),
                    "a routine confirmation is neutral, not an alarm");
            assertTrue(bar[0].isVisible(), "the bar is visible while it shows a message");
            assertTrue(bar[0].autoDismissForTesting() != null,
                    "the auto-dismiss countdown is running");
            assertEquals(M3StatusBar.DEFAULT_DURATION_MS,
                    (int) bar[0].autoDismissForTesting().getDuration().toMillis(),
                    "a plain message uses the default duration");

            // Simulate the countdown elapsing.
            bar[0].autoDismissForTesting().setDuration(javafx.util.Duration.millis(1));
            bar[0].autoDismissForTesting().playFromStart();
        });
        assertTrue(awaitCondition(() -> !fx(bar[0]::isShowing), 4000),
                "the message dismisses itself");
        // The strip fades out before the bar collapses, so the bar goes invisible a beat later.
        assertTrue(awaitCondition(() -> !fx(bar[0]::isVisible), 4000),
                "an idle bar is invisible");
    }

    @Test
    void hoveringPausesTheCountdownButNotTheDisplayCap() throws Exception {
        runOnFx(() -> {
            M3StatusBar bar = barInScene();
            bar.show("Reading a long message");
            M3StatusStrip strip = bar.currentStripForTesting();
            strip.fireEvent(hover(MouseEvent.MOUSE_ENTERED));
            assertEquals(Animation.Status.PAUSED, bar.autoDismissForTesting().getStatus(),
                    "the pointer resting on the strip pauses the countdown");
            assertEquals(Animation.Status.RUNNING, bar.maxDisplayForTesting().getStatus(),
                    "the display cap keeps running while hovered");

            strip.fireEvent(hover(MouseEvent.MOUSE_EXITED));
            assertEquals(Animation.Status.RUNNING, bar.autoDismissForTesting().getStatus(),
                    "leaving the strip resumes the countdown");
        });
    }

    @Test
    void theDisplayCapEndsAHoveredMessage() throws Exception {
        M3StatusBar[] bar = new M3StatusBar[1];
        runOnFx(() -> {
            bar[0] = barInScene();
            bar[0].show("Stuck open?");
            bar[0].currentStripForTesting().fireEvent(hover(MouseEvent.MOUSE_ENTERED));
            bar[0].maxDisplayForTesting().setDuration(javafx.util.Duration.millis(1));
            bar[0].maxDisplayForTesting().playFromStart();
        });
        assertTrue(awaitCondition(() -> !fx(bar[0]::isShowing), 4000),
                "the cap dismisses a hovered message");
    }

    @Test
    void theActionRunsOnceAndThenDismisses() throws Exception {
        AtomicInteger runs = new AtomicInteger();
        runOnFx(() -> {
            M3StatusBar bar = barInScene();
            bar.show("Member deleted", "Undo", runs::incrementAndGet);
            M3StatusStrip strip = bar.currentStripForTesting();
            assertEquals("Undo", strip.getActionText(), "the action label is on the strip");
            assertTrue(strip.actionButtonForTesting().isVisible(), "the action is visible");
            assertEquals(M3StatusBar.ACTION_DURATION_MS,
                    (int) bar.autoDismissForTesting().getDuration().toMillis(),
                    "a message with an action stays longer");

            strip.actionButtonForTesting().fire();
            assertEquals(1, runs.get(), "the action ran once");
            assertFalse(bar.isShowing(), "the strip dismisses itself after the action");
        });
    }

    @Test
    void theDismissButtonClosesTheStrip() throws Exception {
        runOnFx(() -> {
            M3StatusBar bar = barInScene();
            bar.show("Export ready");
            M3StatusStrip strip = bar.currentStripForTesting();
            assertEquals("Dismiss", strip.dismissButtonForTesting().getAccessibleText(),
                    "the dismiss button says what it does");
            assertNotNull(strip.dismissButtonForTesting().getTooltip(),
                    "the dismiss button explains itself on hover");
            strip.dismissButtonForTesting().fire();
            assertFalse(bar.isShowing(), "the dismiss button closes the strip");
        });
    }

    @Test
    void eachVariantCarriesItsOwnStyleClass() throws Exception {
        runOnFx(() -> {
            M3StatusBar bar = barInScene();
            bar.show("Saved", M3StatusStrip.Variant.SUCCESS);
            M3StatusStrip strip = bar.currentStripForTesting();
            assertTrue(strip.getStyleClass().contains("m3-status-strip-success"));
            assertFalse(strip.getStyleClass().contains("m3-status-strip-info"),
                    "the previous variant class is removed, not stacked");

            bar.dismiss();
            bar.show("Save failed", M3StatusStrip.Variant.ERROR);
            M3StatusStrip error = bar.currentStripForTesting();
            assertTrue(error.getStyleClass().contains("m3-status-strip-error"));
            assertEquals(M3StatusStrip.Variant.ERROR, error.getVariant());
        });
    }

    @Test
    void messagesQueueAndShowOneAtATime() throws Exception {
        M3StatusBar[] bar = new M3StatusBar[1];
        runOnFx(() -> {
            bar[0] = barInScene();
            bar[0].show("First message");
            bar[0].show("Second message", "Undo", () -> { });
            assertEquals("First message", bar[0].currentStripForTesting().getMessage(),
                    "the first message keeps the strip");
            assertEquals(1, bar[0].queuedCountForTesting(), "the second message waits");

            bar[0].dismiss();
            assertNull(bar[0].currentStripForTesting(),
                    "dismissing clears the strip immediately");
        });
        assertTrue(awaitCondition(() -> fx(() -> bar[0].isShowing()), 4000),
                "the queued message takes the strip");
        runOnFx(() -> assertEquals("Second message",
                bar[0].currentStripForTesting().getMessage(), "messages show in order"));
    }

    @Test
    void anIdleBarHoldsNoSpaceAndNeverAsksForFocus() throws Exception {
        runOnFx(() -> {
            // The shell hosts the bar as a BorderPane bottom row, so that is how it is measured.
            M3StatusBar bar = new M3StatusBar();
            BorderPane shell = new BorderPane(new StackPane());
            shell.setBottom(bar);
            new Scene(shell, 800, 600);
            shell.applyCss();
            shell.layout();
            assertEquals(0.0, bar.getHeight(), 0.001,
                    "an idle bar takes no height, so the shell's row collapses");
            assertFalse(bar.isFocusTraversable(), "the bar is not a tab stop");

            bar.show("Saved");
            // A live scene pulses CSS before layout, which is what gives the new strip its skin;
            // layout alone would measure it at zero because the skin is not built yet.
            shell.applyCss();
            shell.layout();
            assertTrue(bar.getHeight() > 0, "a showing bar takes its row: height="
                    + bar.getHeight() + " pref=" + bar.prefHeight(-1) + " min="
                    + bar.minHeight(-1) + " children=" + bar.getChildrenUnmodifiable().size()
                    + " stripPref=" + (bar.currentStripForTesting() == null
                            ? "none" : bar.currentStripForTesting().prefHeight(-1)));
            assertFalse(bar.currentStripForTesting().isFocusTraversable(),
                    "the strip itself is not a tab stop");
            assertFalse(bar.isFocused(), "showing a message does not move focus");
        });
    }

    /** Polls a condition that needs the FX thread until it holds or the timeout elapses. */
    private static boolean awaitCondition(Supplier<Boolean> condition, long timeoutMs) {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        while (System.nanoTime() < deadline) {
            try {
                if (Boolean.TRUE.equals(condition.get())) {
                    return true;
                }
                Thread.sleep(50);
            } catch (Exception e) {
                return false;
            }
        }
        return false;
    }
}
