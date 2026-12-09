package io.m3fx.controls.internal;

import io.m3fx.core.theme.ColorRole;
import io.m3fx.core.theme.M3Theme;
import io.m3fx.core.token.ElevationLevel;
import io.m3fx.core.token.MotionTokens;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.scene.Node;
import javafx.util.Duration;

public final class ElevationShadow {

    private ElevationShadow() {}

    public static void applyTo(Node node, ElevationLevel level, M3Theme theme) {
        if (level == ElevationLevel.LEVEL0) {
            node.setEffect(null);
            return;
        }
        node.setEffect(level.toEffect(theme == null ? null : theme.get(ColorRole.SHADOW)));
    }

    public static void animateTo(Node node, ElevationLevel from, ElevationLevel to, M3Theme theme) {
        animateTo(node, from, to, theme == null ? null : theme.get(ColorRole.SHADOW));
    }

    public static void animateTo(
            Node node, ElevationLevel from, ElevationLevel to, javafx.scene.paint.Color shadowColor) {
        Object existing = node.getProperties().get("m3fx.elevation-timeline");
        if (existing instanceof Timeline running) {
            running.stop();
        }
        if (from == to) {
            applyLevel(node, to, shadowColor);
            return;
        }
        applyLevel(node, to, shadowColor);
        if (node.getEffect() instanceof javafx.scene.effect.DropShadow shadow) {
            javafx.scene.paint.Color target = shadow.getColor();
            javafx.scene.paint.Color start =
                    new javafx.scene.paint.Color(
                            target.getRed(), target.getGreen(), target.getBlue(), 0);
            shadow.setColor(start);
            Timeline timeline =
                    new Timeline(
                            new KeyFrame(
                                    Duration.millis(MotionTokens.DURATION_SHORT_3),
                                    new KeyValue(
                                            shadow.colorProperty(),
                                            target,
                                            MotionTokens.standard())));
            node.getProperties().put("m3fx.elevation-timeline", timeline);
            timeline.setOnFinished(e -> node.getProperties().remove("m3fx.elevation-timeline"));
            timeline.play();
        }
    }

    private static void applyLevel(
            Node node, ElevationLevel level, javafx.scene.paint.Color shadowColor) {
        if (level == ElevationLevel.LEVEL0) {
            node.setEffect(null);
            return;
        }
        node.setEffect(level.toEffect(shadowColor));
    }
}
