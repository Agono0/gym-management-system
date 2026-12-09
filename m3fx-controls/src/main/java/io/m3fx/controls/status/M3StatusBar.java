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

public class M3StatusBar extends StackPane {

    public static final int DEFAULT_DURATION_MS = 4000;

    public static final int ACTION_DURATION_MS = 10_000;

    public static final int MAX_DISPLAY_MS = 30_000;

    public static final double FLOATING_MAX_WIDTH = 512;

    private static final String PRESENTER_KEY = "m3fx.status.presenter";

    private static final int SLIDE_IN_PX = 12;

    private record Message(String text, M3StatusStrip.Variant variant, String actionText,
                           Runnable action) { }

    private final Deque<Message> queue = new ArrayDeque<>();
    private final PauseTransition gap =
            new PauseTransition(Duration.millis(MotionTokens.DURATION_SHORT_2));
    private M3StatusStrip current;
    private PauseTransition autoDismiss;
    private PauseTransition maxDisplay;
    private boolean floating;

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
                M3StatusBar registered = findIn(newScene);
                if (registered == null || registered.floating) {
                    newScene.getProperties().put(PRESENTER_KEY, this);
                }
            }
        });
    }

    public void markAsFloatingFallback() {
        this.floating = true;
    }

    public static M3StatusBar findIn(Scene scene) {
        if (scene == null) {
            return null;
        }
        Object presenter = scene.getProperties().get(PRESENTER_KEY);
        return presenter instanceof M3StatusBar bar ? bar : null;
    }

    public void show(String text) {
        show(text, M3StatusStrip.Variant.INFO);
    }

    public void show(String text, M3StatusStrip.Variant variant) {
        show(text, variant, null, null);
    }

    public void show(String text, String actionText, Runnable action) {
        show(text, M3StatusStrip.Variant.INFO, actionText, action);
    }

    public void show(String text, M3StatusStrip.Variant variant, String actionText,
                     Runnable action) {
        queue.add(new Message(text == null ? "" : text,
                variant == null ? M3StatusStrip.Variant.INFO : variant, actionText, action));
        pump();
    }

    public boolean isShowing() {
        return current != null;
    }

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

    private void finish(M3StatusStrip strip) {
        if (current != null) {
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

    @Override
    protected double computeMinHeight(double width) {
        return isVisible() ? super.computeMinHeight(width) : 0;
    }

    @Override
    protected double computePrefHeight(double width) {
        return isVisible() ? super.computePrefHeight(width) : 0;
    }

    final M3StatusStrip currentStripForTesting() {
        return current;
    }

    final PauseTransition autoDismissForTesting() {
        return autoDismiss;
    }

    final PauseTransition maxDisplayForTesting() {
        return maxDisplay;
    }

    final int queuedCountForTesting() {
        return queue.size();
    }
}
