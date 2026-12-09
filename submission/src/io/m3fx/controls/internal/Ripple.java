package io.m3fx.controls.internal;

import io.m3fx.core.token.MotionTokens;
import io.m3fx.core.token.StateOpacity;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.PauseTransition;
import javafx.animation.ScaleTransition;
import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.util.Duration;
import java.util.function.Supplier;

/**
 * Shared M3 ripple helper: an expanding circle that grows from the press point, stays expanded
 * while pressed, and fades out on release. Timings follow Material Web v2.5.0 ({@code ripple.ts},
 * {@code _ripple.scss}): 450ms standard-easing grow, 105ms fade-in, 225ms minimum hold, 375ms
 * linear fade-out. The soft radial-gradient edge of the web ripple is not reproduced (the circle
 * is a flat disc whose final radius still covers the farthest corner).
 *
 * <p>Components call {@link #attach(Node, Pane)} with an overlay region; the ripple circle is
 * added to that region on press and animated with {@link MotionTokens} timing. The region should
 * be clipped by the owning control (rounded clip) so the ink never leaves the component bounds.
 * Ripples self-clean: the fade removes the circle, and {@link #detach(Node, Pane)} stops any
 * active ripple (call from skin dispose).
 */
public final class Ripple {

    private static final String HANDLER = "m3fx.ripple-handler";
    private static final String ACTIVE = "m3fx.ripple-active";

    /**
     * Ripple ink alpha: the pressed state-layer opacity, as in Material Web's ripple
     * ({@code pressed-opacity}, {@code ripple/internal/_ripple.scss} v2.5.0).
     */
    private static final double INK_ALPHA = StateOpacity.PRESSED;

    /** Grow duration of the press ripple (Material Web {@code PRESS_GROW_MS}, ripple.ts v2.5.0). */
    static final double GROW_MS = 450;

    /** Fade-in of the pressed layer ({@code transition-duration: 105ms}, _ripple.scss). */
    static final double FADE_IN_MS = 105;

    /** Fade-out after release ({@code transition: opacity 375ms linear}, _ripple.scss). */
    static final double FADE_OUT_MS = 375;

    /**
     * A release earlier than this after the press waits for it before the fade-out starts
     * ({@code MINIMUM_PRESS_MS}, ripple.ts).
     */
    static final double MINIMUM_PRESS_MS = 225;

    /** Initial ripple diameter as a share of the largest dimension ({@code INITIAL_ORIGIN_SCALE}). */
    static final double INITIAL_ORIGIN_SCALE = 0.2;

    /** Extra radius past the container diagonal, so the ink always covers the corners. */
    static final double PADDING = 10;

    /** Minimum width of the soft edge, in px (Material Web {@code SOFT_EDGE_MINIMUM_SIZE}). */
    static final double SOFT_EDGE_MINIMUM_SIZE = 75;

    /** Soft edge as a fraction of the container's larger side (Material Web ratio). */
    static final double SOFT_EDGE_CONTAINER_RATIO = 0.35;

    /** Fraction of the radius that stays fully opaque before the soft edge begins. */
    static final double SOFT_EDGE_OPAQUE_FRACTION = 0.65;

    private Ripple() {}

    /**
     * Attaches a press ripple to a node.
     *
     * @param target the interactive node
     * @param layer a full-size pane the ripple circle is drawn inside (must be mouse-transparent)
     */
    public static void attach(Node target, Pane layer) {
        attach(target, layer, () -> new Color(1, 1, 1, 1));
    }

    /**
     * Attaches a press ripple with a per-press ink color (usually the component's content color,
     * resolved live so dark themes ripple correctly).
     *
     * @param target the interactive node
     * @param layer a full-size pane the ripple circle is drawn inside (must be mouse-transparent)
     * @param ink supplier for the ripple ink color
     */
    public static void attach(Node target, Pane layer, Supplier<Color> ink) {
        detach(target, layer);
        layer.setMouseTransparent(true);
        EventHandler<MouseEvent> pressed =
            event -> {
                    if (target.isDisabled() || event.getButton() != MouseButton.PRIMARY) {
                        return;
                    }
                    double w =
                            layer.getWidth() <= 0
                                    ? target.getLayoutBounds().getWidth()
                                    : layer.getWidth();
                    double h =
                            layer.getHeight() <= 0
                                    ? target.getLayoutBounds().getHeight()
                                    : layer.getHeight();
                    double pressX = event.getX();
                    double pressY = event.getY();
                    // Material Web sizes the ink from the container's diagonal, not from the press
                    // point: maxRadius = hypot + PADDING, grown by a soft edge so the gradient has
                    // room to fade out instead of ending on a hard circle.
                    double maxDim = Math.max(w, h);
                    double softEdge =
                            Math.max(SOFT_EDGE_CONTAINER_RATIO * maxDim, SOFT_EDGE_MINIMUM_SIZE);
                    double initialRadius =
                            Math.max(1.0, Math.floor(maxDim * INITIAL_ORIGIN_SCALE) / 2);
                    double finalRadius = (Math.hypot(w, h) + PADDING + softEdge) / 2;
                    double targetScale = Math.max(1.0, finalRadius / initialRadius);
                    Color base = ink == null ? Color.WHITE : ink.get();
                    if (base == null) {
                        base = Color.WHITE;
                    }
                    Circle ripple = new Circle(pressX, pressY, initialRadius);
                    // Soft edge: opaque through the body, fading to nothing at the rim, so the ink
                    // reads as a wave rather than a disc that appears.
                    Color inkColor =
                            new Color(base.getRed(), base.getGreen(), base.getBlue(), INK_ALPHA);
                    ripple.setFill(
                            new RadialGradient(
                                    0,
                                    0,
                                    0.5,
                                    0.5,
                                    0.5,
                                    true,
                                    CycleMethod.NO_CYCLE,
                                    new Stop(0, inkColor),
                                    new Stop(SOFT_EDGE_OPAQUE_FRACTION, inkColor),
                                    new Stop(1, Color.TRANSPARENT)));
                    ripple.setMouseTransparent(true);
                    layer.getChildren().add(ripple);
                    ScaleTransition scale =
                            new ScaleTransition(
                                    Duration.millis(GROW_MS), ripple);
                    scale.setToX(targetScale);
                    scale.setToY(targetScale);
                    scale.setInterpolator(MotionTokens.standard());
                    // Only one ripple may be held at a time; retire any previous one.
                    fadeOutActive(layer);
                    ripple.setOpacity(0);
                    FadeTransition fadeIn = new FadeTransition(Duration.millis(FADE_IN_MS), ripple);
                    fadeIn.setFromValue(0);
                    fadeIn.setToValue(1);
                    fadeIn.setInterpolator(Interpolator.LINEAR);
                    fadeIn.play();
                    scale.play();
                    ActiveRipple active = new ActiveRipple(ripple, scale, null);
                    active.fadeIn = fadeIn;
                    active.pressedAtNanos = System.nanoTime();
                    layer.getProperties().put(ACTIVE, active);
                };
        EventHandler<MouseEvent> released = event -> releaseActive(layer);
        // Insurance: a press whose release is lost (e.g. the window loses focus) must not leave
        // the ink stuck expanded.
        javafx.beans.value.ChangeListener<Scene> sceneGone = (obs, oldV, newV) -> {
            if (newV == null) {
                fadeOutActive(layer);
            }
        };
        target.addEventHandler(MouseEvent.MOUSE_PRESSED, pressed);
        target.addEventHandler(MouseEvent.MOUSE_RELEASED, released);
        target.sceneProperty().addListener(sceneGone);
        layer.getProperties().put(HANDLER, new Object[] {pressed, released, sceneGone});
    }

    /** Removes the ripple press handler and any active ripple nodes from the layer. */
    public static void detach(Node target, Pane layer) {
        Object registered = layer.getProperties().remove(HANDLER);
        if (registered instanceof Object[] handlers && handlers.length == 3) {
            @SuppressWarnings("unchecked")
            EventHandler<MouseEvent> pressed = (EventHandler<MouseEvent>) handlers[0];
            @SuppressWarnings("unchecked")
            EventHandler<MouseEvent> released = (EventHandler<MouseEvent>) handlers[1];
            @SuppressWarnings("unchecked")
            javafx.beans.value.ChangeListener<Scene> sceneGone =
                    (javafx.beans.value.ChangeListener<Scene>) handlers[2];
            target.removeEventHandler(MouseEvent.MOUSE_PRESSED, pressed);
            target.removeEventHandler(MouseEvent.MOUSE_RELEASED, released);
            target.sceneProperty().removeListener(sceneGone);
        }
        stopActive(layer);
        layer.getChildren().clear();
    }

    /**
     * Release: fades out, but not before the ripple has been held for {@link #MINIMUM_PRESS_MS}.
     */
    private static void releaseActive(Pane layer) {
        Object active = layer.getProperties().get(ACTIVE);
        if (!(active instanceof ActiveRipple ripple) || ripple.fade != null || ripple.hold != null) {
            return;
        }
        double heldMs = (System.nanoTime() - ripple.pressedAtNanos) / 1_000_000.0;
        if (heldMs >= MINIMUM_PRESS_MS) {
            fadeOutActive(layer);
            return;
        }
        PauseTransition hold = new PauseTransition(Duration.millis(MINIMUM_PRESS_MS - heldMs));
        ripple.hold = hold;
        hold.setOnFinished(e -> {
            if (layer.getProperties().get(ACTIVE) == ripple) {
                fadeOutActive(layer);
            }
        });
        hold.play();
    }

    /** Fades out the held ripple (on cancel, a newer press, or after the minimum hold). */
    private static void fadeOutActive(Pane layer) {
        Object active = layer.getProperties().remove(ACTIVE);
        if (!(active instanceof ActiveRipple ripple) || ripple.fade != null) {
            return;
        }
        if (ripple.hold != null) {
            ripple.hold.stop();
        }
        if (ripple.fadeIn != null) {
            ripple.fadeIn.stop();
        }
        FadeTransition fade =
                new FadeTransition(Duration.millis(FADE_OUT_MS), ripple.circle);
        fade.setFromValue(ripple.circle.getOpacity());
        fade.setToValue(0.0);
        fade.setInterpolator(Interpolator.LINEAR);
        fade.setOnFinished(e -> layer.getChildren().remove(ripple.circle));
        ripple.fade = fade;
        fade.play();
    }

    /** Stops and removes the active ripple without a fade (skin dispose). */
    private static void stopActive(Pane layer) {
        Object active = layer.getProperties().remove(ACTIVE);
        if (active instanceof ActiveRipple ripple) {
            ripple.scale.stop();
            if (ripple.hold != null) {
                ripple.hold.stop();
            }
            if (ripple.fadeIn != null) {
                ripple.fadeIn.stop();
            }
            if (ripple.fade != null) {
                ripple.fade.stop();
            }
            layer.getChildren().remove(ripple.circle);
        }
    }

    /** One in-flight ripple: the expanding circle plus its transitions. */
    private static final class ActiveRipple {
        final Circle circle;
        final ScaleTransition scale;
        FadeTransition fade; // null while the ripple is still held
        FadeTransition fadeIn;
        PauseTransition hold; // minimum-hold wait after an early release
        long pressedAtNanos;

        ActiveRipple(Circle circle, ScaleTransition scale, FadeTransition fade) {
            this.circle = circle;
            this.scale = scale;
            this.fade = fade;
        }
    }
}
