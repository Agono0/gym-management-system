package io.m3fx.controls.internal;

import io.m3fx.core.token.MotionTokens;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.input.MouseEvent;
import javafx.util.Duration;

public final class MotionUtil {

    private static final String PRESS_SCALE_HANDLERS = "m3fx.press-scale-handlers";
    private static final String TRACKED_TIMELINE_KEY = "m3fx.motion.tracked-timeline";
    private static final String SCENE_CLEANUP_LISTENER_KEY = "m3fx.motion.scene-cleanup-listener";

    public enum MotionDirection {
        UP,
        DOWN,
        LEFT,
        RIGHT
    }

    private static final double ENTER_OFFSET_PX = 14.0;
    private static final double ENTER_SCALE_FROM = 0.98;
    private static final double EXIT_LIFT_PX = 8.0;
    private static final double EXIT_SCALE_TO = 0.99;
    private static final double SPLASH_IN_SCALE_FROM = 1.06;
    private static final double SPLASH_OUT_SCALE_TO = 1.04;
    private static final double SHAKE_OFFSET_PX = 12.0;
    private static final double SHAKE_PULSE_OPACITY = 0.55;

    private MotionUtil() {}

    public static void addPressScale(Node node) {
        addPressScale(node, 0.97);
    }

    public static void addPressScale(Node node, double pressedScale) {
        removePressScale(node);
        javafx.event.EventHandler<MouseEvent> pressed = e -> {
            if (!MotionTokens.isReducedMotion()) {
                SpringAnimation.animateScale(node, pressedScale, SpringAnimation.FAST);
            }
        };
        javafx.event.EventHandler<MouseEvent> released = e -> {
            if (MotionTokens.isReducedMotion()) {
                node.setScaleX(1.0);
                node.setScaleY(1.0);
            } else {
                SpringAnimation.animateScale(node, 1.0, SpringAnimation.BOUNCY);
            }
        };
        node.addEventHandler(MouseEvent.MOUSE_PRESSED, pressed);
        node.addEventHandler(MouseEvent.MOUSE_RELEASED, released);
        node.getProperties().put(PRESS_SCALE_HANDLERS, new javafx.event.EventHandler<?>[] {pressed, released});
    }

    public static void removePressScale(Node node) {
        Object handlers = node.getProperties().remove(PRESS_SCALE_HANDLERS);
        if (handlers instanceof javafx.event.EventHandler<?>[] registered) {
            @SuppressWarnings("unchecked")
            javafx.event.EventHandler<MouseEvent> pressed =
                    (javafx.event.EventHandler<MouseEvent>) registered[0];
            @SuppressWarnings("unchecked")
            javafx.event.EventHandler<MouseEvent> released =
                    (javafx.event.EventHandler<MouseEvent>) registered[1];
            node.removeEventHandler(MouseEvent.MOUSE_PRESSED, pressed);
            node.removeEventHandler(MouseEvent.MOUSE_RELEASED, released);
        }
        if (handlers != null || Platform.isFxApplicationThread()) {
            SpringAnimation.stop(node.scaleXProperty());
            SpringAnimation.stop(node.scaleYProperty());
        }
        node.setScaleX(1.0);
        node.setScaleY(1.0);
    }

    public static void slideIn(Node node, double fromY, int millis) {
        requireFxThread("slideIn");
        stopTracked(node);
        SpringAnimation.stopTransforms(node);
        installSceneExitCleanup(node);

        if (MotionTokens.isReducedMotion()) {
            node.setTranslateY(0);
            Timeline fade = new Timeline(new KeyFrame(
                    Duration.millis(Math.min(millis, MotionTokens.DURATION_REDUCED_FADE)),
                    new KeyValue(node.opacityProperty(), 1.0, Interpolator.LINEAR)));
            fade.setOnFinished(e -> {
                node.setOpacity(1.0);
                clearTracked(node);
            });
            track(node, fade);
            fade.play();
            return;
        }
        node.setOpacity(0);
        node.setTranslateY(fromY);

        Timeline timeline = new Timeline(new KeyFrame(
                Duration.millis(millis),
                new KeyValue(node.translateYProperty(), 0, MotionTokens.emphasizedDecelerate()),
                new KeyValue(node.opacityProperty(), 1.0, Interpolator.LINEAR)));
        timeline.setOnFinished(e -> {
            node.setOpacity(1.0);
            node.setTranslateY(0);
            clearTracked(node);
        });
        track(node, timeline);
        timeline.play();
    }

    public static void slideInSpring(Node node, double fromY) {
        requireFxThread("slideInSpring");
        stopTracked(node);
        SpringAnimation.stopTransforms(node);
        SpringAnimation.stop(node.opacityProperty());
        installSceneExitCleanup(node);

        if (MotionTokens.isReducedMotion()) {
            node.setTranslateY(0);
            node.setOpacity(1);
            return;
        }
        node.setOpacity(0);
        node.setTranslateY(fromY);
        SpringAnimation.animate(
                node.translateYProperty(), 0, SpringAnimation.DEFAULT, () -> node.setTranslateY(0));
        SpringAnimation.animate(
                node.opacityProperty(), 1, SpringAnimation.GENTLE, null);
    }

    public static void enter(Node node) {
        enter(node, MotionDirection.UP);
    }

    public static void enter(Node node, MotionDirection direction) {
        enter(node, direction, ENTER_SCALE_FROM);
    }

    public static void enter(Node node, MotionDirection direction, double fromScale) {
        requireFxThread("enter");
        stopTracked(node);
        SpringAnimation.stopTransforms(node);
        installSceneExitCleanup(node);

        if (MotionTokens.isReducedMotion()) {
            resetTransforms(node);
            Timeline fade = reducedFade(node, 1.0);
            fade.setOnFinished(e -> clearTracked(node));
            track(node, fade);
            fade.play();
            return;
        }

        node.setOpacity(0);
        node.setTranslateX(offsetX(direction));
        node.setTranslateY(offsetY(direction));
        node.setScaleX(fromScale);
        node.setScaleY(fromScale);

        SpringAnimation.animateTranslation(node, 0, 0, SpringAnimation.DEFAULT);
        if (fromScale != 1.0) {
            SpringAnimation.animateScale(node, 1.0, SpringAnimation.DEFAULT);
        }
        Timeline timeline = new Timeline(new KeyFrame(
                Duration.millis(MotionTokens.DURATION_MEDIUM_2),
                new KeyValue(node.opacityProperty(), 1.0, MotionTokens.emphasizedDecelerate())));
        timeline.setOnFinished(e -> clearTracked(node));
        track(node, timeline);
        timeline.play();
    }

    public static void exit(Node node, Runnable onDone) {
        requireFxThread("exit");
        stopTracked(node);
        SpringAnimation.stopTransforms(node);
        installSceneExitCleanup(node);

        boolean[] done = {false};
        Runnable finish = () -> {
            if (done[0]) {
                return;
            }
            done[0] = true;
            SpringAnimation.stopTransforms(node);
            resetTransforms(node);
            clearTracked(node);
            if (onDone != null) {
                onDone.run();
            }
        };

        if (MotionTokens.isReducedMotion()) {
            Timeline timeline = reducedFade(node, 0.0);
            timeline.setOnFinished(e -> finish.run());
            track(node, timeline);
            timeline.play();
            return;
        }

        SpringAnimation.animate(
                node.translateYProperty(),
                node.getTranslateY() - EXIT_LIFT_PX,
                SpringAnimation.FAST,
                null);
        SpringAnimation.animateScale(node, EXIT_SCALE_TO, SpringAnimation.FAST);
        Timeline timeline = new Timeline(new KeyFrame(
                Duration.millis(MotionTokens.DURATION_MEDIUM_2),
                new KeyValue(node.opacityProperty(), 0.0, MotionTokens.emphasizedAccelerate())));
        timeline.setOnFinished(e -> finish.run());
        track(node, timeline);
        timeline.play();
    }

    public static void splashIn(Node node) {
        requireFxThread("splashIn");
        stopTracked(node);
        SpringAnimation.stopTransforms(node);
        installSceneExitCleanup(node);

        resetTransforms(node);
        if (MotionTokens.isReducedMotion()) {
            Timeline fade = reducedFade(node, 1.0);
            fade.setOnFinished(e -> clearTracked(node));
            track(node, fade);
            fade.play();
            return;
        }
        node.setOpacity(0.0);
        node.setScaleX(SPLASH_IN_SCALE_FROM);
        node.setScaleY(SPLASH_IN_SCALE_FROM);

        Interpolator ease = MotionTokens.containerEase();
        Timeline timeline = new Timeline(new KeyFrame(
                Duration.millis(MotionTokens.APPLE_SPLASH_DURATION),
                new KeyValue(node.opacityProperty(), 1.0, ease),
                new KeyValue(node.scaleXProperty(), 1.0, ease),
                new KeyValue(node.scaleYProperty(), 1.0, ease)));
        timeline.setOnFinished(e -> clearTracked(node));
        track(node, timeline);
        timeline.play();
    }

    public static void splashOut(Node node, Runnable onDone) {
        requireFxThread("splashOut");
        stopTracked(node);
        SpringAnimation.stopTransforms(node);
        installSceneExitCleanup(node);

        boolean[] done = {false};
        Runnable finish = () -> {
            if (done[0]) {
                return;
            }
            done[0] = true;
            SpringAnimation.stopTransforms(node);
            resetTransforms(node);
            clearTracked(node);
            if (onDone != null) {
                onDone.run();
            }
        };

        if (MotionTokens.isReducedMotion()) {
            Timeline timeline = reducedFade(node, 0.0);
            timeline.setOnFinished(e -> finish.run());
            track(node, timeline);
            timeline.play();
            return;
        }

        Interpolator ease = MotionTokens.appleFadeEase();
        Timeline timeline = new Timeline(new KeyFrame(
                Duration.millis(MotionTokens.DURATION_MEDIUM_2),
                new KeyValue(node.opacityProperty(), 0.0, ease),
                new KeyValue(node.scaleXProperty(), SPLASH_OUT_SCALE_TO, ease),
                new KeyValue(node.scaleYProperty(), SPLASH_OUT_SCALE_TO, ease)));
        timeline.setOnFinished(e -> finish.run());
        track(node, timeline);
        timeline.play();
    }

    public static void shake(Node node) {
        requireFxThread("shake");
        stopTracked(node);
        SpringAnimation.stopTransforms(node);
        installSceneExitCleanup(node);

        if (MotionTokens.isReducedMotion()) {
            Timeline timeline = new Timeline(
                    new KeyFrame(Duration.millis(MotionTokens.DURATION_REDUCED_FADE / 2),
                            new KeyValue(node.opacityProperty(), SHAKE_PULSE_OPACITY,
                                    Interpolator.LINEAR)),
                    new KeyFrame(Duration.millis(MotionTokens.DURATION_REDUCED_FADE),
                            new KeyValue(node.opacityProperty(), 1.0, Interpolator.LINEAR)));
            timeline.setOnFinished(e -> {
                node.setOpacity(1.0);
                clearTracked(node);
            });
            track(node, timeline);
            timeline.play();
            return;
        }

        node.setTranslateX(-SHAKE_OFFSET_PX);
        SpringAnimation.animate(node.translateXProperty(), 0, SpringAnimation.BOUNCY, null);
    }

    public static void morphFromBounds(Node node, Bounds startBoundsInScene, boolean animate, Runnable onDone) {
        requireFxThread("morphFromBounds");
        if (!animate
                || MotionTokens.isReducedMotion()
                || node.getScene() == null
                || !isUsableBounds(startBoundsInScene)) {
            if (onDone != null) {
                onDone.run();
            }
            return;
        }

        stopTracked(node);
        SpringAnimation.stopTransforms(node);
        installSceneExitCleanup(node);

        node.setTranslateX(0);
        node.setTranslateY(0);
        node.setScaleX(1.0);
        node.setScaleY(1.0);
        Bounds layout = node.getLayoutBounds();
        Point2D refMin = node.localToScene(layout.getMinX(), layout.getMinY());
        double refWidth = layout.getWidth();
        double refHeight = layout.getHeight();
        if (refMin == null
                || refWidth <= 0
                || refHeight <= 0
                || !Double.isFinite(refMin.getX())
                || !Double.isFinite(refMin.getY())) {
            if (onDone != null) {
                onDone.run();
            }
            return;
        }

        double scaleX = startBoundsInScene.getWidth() / refWidth;
        double scaleY = startBoundsInScene.getHeight() / refHeight;
        double translateX = startBoundsInScene.getMinX() - refMin.getX() - (1 - scaleX) * refWidth / 2;
        double translateY = startBoundsInScene.getMinY() - refMin.getY() - (1 - scaleY) * refHeight / 2;
        if (!Double.isFinite(scaleX)
                || !Double.isFinite(scaleY)
                || !Double.isFinite(translateX)
                || !Double.isFinite(translateY)) {
            if (onDone != null) {
                onDone.run();
            }
            return;
        }
        node.setScaleX(scaleX);
        node.setScaleY(scaleY);
        node.setTranslateX(translateX);
        node.setTranslateY(translateY);

        boolean[] done = {false};
        Runnable finish = () -> {
            if (done[0]) {
                return;
            }
            done[0] = true;
            node.setScaleX(1.0);
            node.setScaleY(1.0);
            node.setTranslateX(0);
            node.setTranslateY(0);
            clearTracked(node);
            if (onDone != null) {
                onDone.run();
            }
        };

        Interpolator ease = MotionTokens.containerEase();
        Timeline timeline = new Timeline(new KeyFrame(
                Duration.millis(MotionTokens.APPLE_SHEET_DURATION),
                new KeyValue(node.scaleXProperty(), 1.0, ease),
                new KeyValue(node.scaleYProperty(), 1.0, ease),
                new KeyValue(node.translateXProperty(), 0, ease),
                new KeyValue(node.translateYProperty(), 0, ease)));
        timeline.setOnFinished(e -> finish.run());
        track(node, timeline);
        timeline.play();
    }

    public static void cancelNodeMotion(Node node) {
        requireFxThread("cancelNodeMotion");
        stopTracked(node);
        SpringAnimation.stopTransforms(node);
        resetTransforms(node);
    }

    private static double offsetX(MotionDirection direction) {
        return switch (direction) {
            case LEFT -> -ENTER_OFFSET_PX;
            case RIGHT -> ENTER_OFFSET_PX;
            default -> 0;
        };
    }

    private static double offsetY(MotionDirection direction) {
        return switch (direction) {
            case UP -> ENTER_OFFSET_PX;
            case DOWN -> -ENTER_OFFSET_PX;
            default -> 0;
        };
    }

    private static boolean isUsableBounds(Bounds bounds) {
        return bounds != null
                && bounds.getWidth() > 0
                && bounds.getHeight() > 0
                && Double.isFinite(bounds.getMinX())
                && Double.isFinite(bounds.getMinY())
                && Double.isFinite(bounds.getWidth())
                && Double.isFinite(bounds.getHeight());
    }

    private static void resetTransforms(Node node) {
        node.setOpacity(1.0);
        node.setTranslateX(0);
        node.setTranslateY(0);
        node.setScaleX(1.0);
        node.setScaleY(1.0);
    }

    private static Timeline reducedFade(Node node, double toOpacity) {
        resetTransforms(node);
        node.setOpacity(1.0 - toOpacity);
        return new Timeline(new KeyFrame(
                Duration.millis(MotionTokens.DURATION_REDUCED_FADE),
                new KeyValue(node.opacityProperty(), toOpacity, Interpolator.LINEAR)));
    }

    private static void track(Node node, Timeline timeline) {
        node.getProperties().put(TRACKED_TIMELINE_KEY, timeline);
    }

    private static void stopTracked(Node node) {
        Object tracked = node.getProperties().remove(TRACKED_TIMELINE_KEY);
        if (tracked instanceof Timeline timeline) {
            timeline.setOnFinished(null);
            timeline.stop();
        }
    }

    private static void clearTracked(Node node) {
        Object tracked = node.getProperties().get(TRACKED_TIMELINE_KEY);
        if (tracked == null || tracked instanceof Timeline t && t.getStatus() == Timeline.Status.STOPPED) {
            node.getProperties().remove(TRACKED_TIMELINE_KEY);
        }
    }

    private static void installSceneExitCleanup(Node node) {
        if (node.getProperties().containsKey(SCENE_CLEANUP_LISTENER_KEY)) {
            return;
        }
        ChangeListener<javafx.scene.Scene> cleanup = (obs, oldScene, newScene) -> {
            if (newScene == null) {
                stopTracked(node);
                SpringAnimation.stopTransforms(node);
                SpringAnimation.stop(node.opacityProperty());
                resetTransforms(node);
            }
        };
        node.sceneProperty().addListener(cleanup);
        node.getProperties().put(SCENE_CLEANUP_LISTENER_KEY, cleanup);
    }

    private static void requireFxThread(String operation) {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException(
                    "MotionUtil." + operation + " must be called on the JavaFX Application Thread");
        }
    }
}
