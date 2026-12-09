package io.m3fx.controls.status;

import io.m3fx.controls.internal.MotionUtil;
import io.m3fx.core.token.MotionTokens;
import java.util.ArrayDeque;
import java.util.Deque;
import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

/**
 * Hosts one {@link M3StatusStrip} at a time, with a FIFO queue, an auto-dismiss countdown that
 * pauses while the pointer rests on the strip, and a hard display cap.
 *
 * <p>Two ways to use it, and the difference is the whole point of the component:
 * <ul>
 *   <li><b>Inline (the app's way):</b> put the bar in the layout, for example as the bottom row
 *       of the shell's {@code BorderPane}. It then owns that row: it covers nothing, and while
 *       it is idle its preferred height is 0, so the row collapses and the content keeps the
 *       space. Nothing about it is in the mouse path of the screen above it.</li>
 *   <li><b>Floating (standalone screens and previews):</b> drop it into a
 *       {@link StackPane}, bound its width ({@code setMaxWidth(FLOATING_MAX_WIDTH)},
 *       {@code setMaxHeight(Region.USE_PREF_SIZE)}) and align it to the bottom. It stays a
 *       bounded, visible bar; it never becomes a full-size pick target.</li>
 * </ul>
 *
 * <p>The bar registers itself as the scene's presenter, so {@link io.m3fx.controls.overlay.M3Overlay}
 * can find the inline bar from any screen in that scene and route feedback to it
 * ({@link #findIn(Scene)}).
 *
 * <p>It never asks for focus: a message that steals the caret from the form the user is typing in
 * is worse than no message.
 *
 * <p>Must be built and driven on the JavaFX Application Thread.
 */
public class M3StatusBar extends StackPane {

    /** How long a plain message stays before it dismisses itself. */
    public static final int DEFAULT_DURATION_MS = 4000;

    /** How long a message with an action stays before it dismisses itself. */
    public static final int ACTION_DURATION_MS = 10_000;

    /**
     * Hard cap on how long a message stays visible: hovering pauses the countdown, but never
     * beyond this deadline, so a hovered strip cannot stay on screen forever.
     */
    public static final int MAX_DISPLAY_MS = 30_000;

    /**
     * The widest a floating strip gets, so it reads as a bar and not as a second window, and narrow
     * enough that its own margin still clears the edges of the content it sits between.
     */
    public static final double FLOATING_MAX_WIDTH = 512;

    /** Scene property key under which the scene's inline bar registers itself. */
    private static final String PRESENTER_KEY = "m3fx.status.presenter";

    /** How far the strip rises while entering. */
    private static final int SLIDE_IN_PX = 12;

    /** One queued message. */
    private record Message(String text, M3StatusStrip.Variant variant, String actionText,
                           Runnable action) { }

    private final Deque<Message> queue = new ArrayDeque<>();
    private final PauseTransition gap =
            new PauseTransition(Duration.millis(MotionTokens.DURATION_SHORT_2));
    private M3StatusStrip current;
    private PauseTransition autoDismiss;
    private PauseTransition maxDisplay;
    /** True for the bounded bar an {@link io.m3fx.controls.overlay.M3Overlay} hosts as a fallback. */
    private boolean floating;

    /** Creates an empty bar: invisible and zero-height until a message arrives. */
    public M3StatusBar() {
        getStyleClass().add("m3-status-bar");
        setAlignment(Pos.CENTER);
        setPickOnBounds(false);
        setVisible(false);
        gap.setOnFinished(e -> pump());
        sceneProperty().addListener((observable, oldScene, newScene) -> {
            if (oldScene != null && oldScene.getProperties().get(PRESENTER_KEY) == this) {
                oldScene.getProperties().remove(PRESENTER_KEY);
            }
            if (newScene != null) {
                // The inline bar wins over a floating fallback whichever of the two enters the
                // scene first: a screen must not end up talking to a bar inside its own overlay
                // when the shell has one in its layout.
                M3StatusBar registered = findIn(newScene);
                if (registered == null || registered.floating) {
                    newScene.getProperties().put(PRESENTER_KEY, this);
                }
            }
        });
    }

    /**
     * Marks this bar as the bounded fallback an overlay hosts when its scene has no inline bar.
     * An inline bar replaces it as the scene's presenter, whichever of the two arrives first.
     */
    public void markAsFloatingFallback() {
        this.floating = true;
    }

    /**
     * Returns the status bar registered for a scene: the inline bar the shell put in its layout.
     *
     * @param scene the scene to look in, may be {@code null}
     * @return the registered bar, or {@code null} when this scene has none
     */
    public static M3StatusBar findIn(Scene scene) {
        if (scene == null) {
            return null;
        }
        Object presenter = scene.getProperties().get(PRESENTER_KEY);
        return presenter instanceof M3StatusBar bar ? bar : null;
    }

    /**
     * Queues a neutral message.
     *
     * @param text the message
     */
    public void show(String text) {
        show(text, M3StatusStrip.Variant.INFO);
    }

    /**
     * Queues a message with a tone.
     *
     * @param text the message
     * @param variant the tone, {@code null} means {@link M3StatusStrip.Variant#INFO}
     */
    public void show(String text, M3StatusStrip.Variant variant) {
        show(text, variant, null, null);
    }

    /**
     * Queues a message with a single action.
     *
     * @param text the message
     * @param actionText the action label
     * @param action the action handler, may be {@code null}
     */
    public void show(String text, String actionText, Runnable action) {
        show(text, M3StatusStrip.Variant.INFO, actionText, action);
    }

    /**
     * Queues a message with a tone and a single action.
     *
     * @param text the message
     * @param variant the tone, {@code null} means {@link M3StatusStrip.Variant#INFO}
     * @param actionText the action label, {@code null} for no action
     * @param action the action handler, may be {@code null}
     */
    public void show(String text, M3StatusStrip.Variant variant, String actionText,
                     Runnable action) {
        queue.add(new Message(text == null ? "" : text,
                variant == null ? M3StatusStrip.Variant.INFO : variant, actionText, action));
        pump();
    }

    /**
     * Returns whether a message is on screen.
     *
     * @return {@code true} while a strip is shown
     */
    public boolean isShowing() {
        return current != null;
    }

    /** Dismisses the current message and shows the next queued one. */
    public void dismiss() {
        if (current == null) {
            return;
        }
        M3StatusStrip strip = current;
        current = null;
        if (autoDismiss != null) {
            autoDismiss.stop();
            autoDismiss = null;
        }
        if (maxDisplay != null) {
            maxDisplay.stop();
            maxDisplay = null;
        }
        if (strip.getScene() == null) {
            finish(strip);
            return;
        }
        FadeTransition fade =
                new FadeTransition(Duration.millis(MotionTokens.DURATION_SHORT_4), strip);
        fade.setToValue(0);
        fade.setInterpolator(MotionTokens.emphasizedAccelerate());
        fade.setOnFinished(e -> finish(strip));
        fade.play();
    }

    /** Removes the strip, collapses the bar and lets the next message in after the gap. */
    private void finish(M3StatusStrip strip) {
        if (current != null) {
            // A newer message already took the slot; this strip is not on screen any more.
            return;
        }
        getChildren().remove(strip);
        setVisible(false);
        gap.playFromStart();
    }

    private void pump() {
        if (current != null || queue.isEmpty()) {
            return;
        }
        Message message = queue.poll();
        M3StatusStrip strip = new M3StatusStrip();
        strip.setMessage(message.text());
        strip.setVariant(message.variant());
        if (message.actionText() != null) {
            strip.setActionText(message.actionText());
            strip.setOnAction(message.action());
        }
        strip.setOnDismiss(this::dismiss);
        current = strip;
        getChildren().setAll(strip);
        setVisible(true);

        autoDismiss = new PauseTransition(Duration.millis(
                message.actionText() != null ? ACTION_DURATION_MS : DEFAULT_DURATION_MS));
        autoDismiss.setOnFinished(e -> dismiss());
        maxDisplay = new PauseTransition(Duration.millis(MAX_DISPLAY_MS));
        maxDisplay.setOnFinished(e -> dismiss());
        // The pointer resting on the strip pauses the countdown (the user is reading it or
        // reaching for the action); leaving resumes it. The cap keeps running regardless.
        strip.setOnMouseEntered(e -> {
            if (autoDismiss != null) {
                autoDismiss.pause();
            }
        });
        strip.setOnMouseExited(e -> {
            if (autoDismiss != null) {
                autoDismiss.play();
            }
        });
        autoDismiss.play();
        maxDisplay.playFromStart();
        if (getScene() != null) {
            MotionUtil.slideInSpring(strip, SLIDE_IN_PX);
        }
    }

    /**
     * Zero height while idle, so the bar's row in a layout collapses instead of holding empty
     * space (the shell keeps it as a {@code BorderPane} bottom row).
     */
    @Override
    protected double computeMinHeight(double width) {
        return isVisible() ? super.computeMinHeight(width) : 0;
    }

    @Override
    protected double computePrefHeight(double width) {
        return isVisible() ? super.computePrefHeight(width) : 0;
    }

    /** The strip on screen, or {@code null} (test seam). */
    final M3StatusStrip currentStripForTesting() {
        return current;
    }

    /** The auto-dismiss countdown for the current message, or {@code null} (test seam). */
    final PauseTransition autoDismissForTesting() {
        return autoDismiss;
    }

    /** The hard display cap for the current message, or {@code null} (test seam). */
    final PauseTransition maxDisplayForTesting() {
        return maxDisplay;
    }

    /** Number of messages waiting behind the visible one (test seam). */
    final int queuedCountForTesting() {
        return queue.size();
    }
}
