package io.m3fx.controls.internal;

import io.m3fx.core.token.MotionTokens;
import io.m3fx.core.token.StateOpacity;
import java.util.Map;
import java.util.WeakHashMap;
import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.scene.Node;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.util.Duration;

public final class StateLayer {

    private static final Map<Region, FadeTransition> ACTIVE = new WeakHashMap<>();
    private static final String LISTENERS = "m3fx.state-layer-listeners";

    private StateLayer() {}

    public static void bind(Node target, Region overlay) {
        requireFxThread("bind");
        unbind(target, overlay);
        overlay.setMouseTransparent(true);
        overlay.setOpacity(0);
        ChangeListener<Boolean> hover = (obs, oldV, newV) -> refresh(target, overlay);
        ChangeListener<Boolean> pressed = (obs, oldV, newV) -> refresh(target, overlay);
        ChangeListener<Boolean> focused = (obs, oldV, newV) -> refresh(target, overlay);
        target.hoverProperty().addListener(hover);
        target.pressedProperty().addListener(pressed);
        target.focusedProperty().addListener(focused);
        ChangeListener<Boolean> focusVisible = (obs, oldV, newV) -> refresh(target, overlay);
        target.focusVisibleProperty().addListener(focusVisible);
        overlay.getProperties().put(LISTENERS,
                new ChangeListener<?>[] {hover, pressed, focused, focusVisible});
    }

    public static void bind(Node target, Region overlay, Color layerColor) {
        if (layerColor != null) {
            overlay.setStyle(
                    "-fx-background-color: "
                            + toWeb(layerColor)
                            + "; -fx-background-radius: inherit;");
        }
        bind(target, overlay);
    }

    public static void unbind(Node target, Region overlay) {
        requireFxThread("unbind");
        Object listeners = overlay.getProperties().remove(LISTENERS);
        if (listeners instanceof ChangeListener<?>[] registered) {
            @SuppressWarnings("unchecked")
            ChangeListener<Boolean> hover = (ChangeListener<Boolean>) registered[0];
            @SuppressWarnings("unchecked")
            ChangeListener<Boolean> pressed = (ChangeListener<Boolean>) registered[1];
            @SuppressWarnings("unchecked")
            ChangeListener<Boolean> focused = (ChangeListener<Boolean>) registered[2];
            target.hoverProperty().removeListener(hover);
            target.pressedProperty().removeListener(pressed);
            target.focusedProperty().removeListener(focused);
            if (registered.length > 3) {
                @SuppressWarnings("unchecked")
                ChangeListener<Boolean> focusVisible = (ChangeListener<Boolean>) registered[3];
                target.focusVisibleProperty().removeListener(focusVisible);
            }
        }
        FadeTransition running = ACTIVE.remove(overlay);
        if (running != null) {
            running.stop();
        }
    }

    private static void refresh(Node target, Region overlay) {
        double to;
        if (target.isPressed()) {
            to = StateOpacity.PRESSED;
        } else if (target.isHover()) {
            to = StateOpacity.HOVER;
        } else if (target.isFocused() && target.isFocusVisible()) {
            to = StateOpacity.FOCUS;
        } else {
            to = 0;
        }
        FadeTransition running = ACTIVE.get(overlay);
        if (running != null) {
            running.stop();
        }
        if (MotionTokens.isReducedMotion()) {
            overlay.setOpacity(to);
            return;
        }
        FadeTransition fade =
                new FadeTransition(Duration.millis(MotionTokens.DURATION_SHORT_2), overlay);
        fade.setFromValue(overlay.getOpacity());
        fade.setToValue(to);
        fade.statusProperty().addListener((obs, oldV, status) -> {
            if (status != Animation.Status.RUNNING) {
                ACTIVE.remove(overlay, fade);
            }
        });
        ACTIVE.put(overlay, fade);
        fade.play();
    }

    private static String toWeb(Color color) {
        return String.format(
                "#%02x%02x%02x",
                (int) Math.round(color.getRed() * 255),
                (int) Math.round(color.getGreen() * 255),
                (int) Math.round(color.getBlue() * 255));
    }

    private static void requireFxThread(String operation) {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException(
                    "StateLayer." + operation + " must be called on the JavaFX Application Thread");
        }
    }
}
