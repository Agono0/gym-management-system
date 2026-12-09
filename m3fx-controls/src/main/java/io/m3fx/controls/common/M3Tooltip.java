package io.m3fx.controls.common;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import javafx.scene.Node;
import javafx.scene.control.Control;
import javafx.scene.control.Tooltip;
import javafx.util.Duration;

public final class M3Tooltip {

    private M3Tooltip() {}

    public static Tooltip plain(String text) {
        Tooltip tooltip = new Tooltip(text == null ? "" : text);
        tooltip.getStyleClass().add("m3-tooltip");
        tooltip.setShowDelay(Duration.millis(500));
        tooltip.setShowDuration(Duration.seconds(5));
        return tooltip;
    }

    public static Tooltip rich(String title, String body, Node action) {
        javafx.scene.layout.VBox box = new javafx.scene.layout.VBox(4);
        javafx.scene.control.Label titleLabel = new javafx.scene.control.Label(title == null ? "" : title);
        titleLabel.getStyleClass().add("m3-tooltip-rich-title");
        javafx.scene.control.Label bodyLabel = new javafx.scene.control.Label(body == null ? "" : body);
        bodyLabel.getStyleClass().add("m3-tooltip-rich-body");
        bodyLabel.setWrapText(true);
        box.getChildren().addAll(titleLabel, bodyLabel);
        if (action != null) {
            box.getChildren().add(action);
        }
        Tooltip tooltip = new Tooltip();
        tooltip.setGraphic(box);
        tooltip.getStyleClass().add("m3-tooltip-rich");
        tooltip.setShowDelay(Duration.millis(500));
        tooltip.setShowDuration(Duration.seconds(5));
        return tooltip;
    }

    private static final Map<Node, Tooltip> INSTALLED =
            Collections.synchronizedMap(new WeakHashMap<>());

    public static void install(Node node, String text) {
        Tooltip tooltip = plain(text);
        if (node instanceof Control control) {
            control.setTooltip(tooltip);
        } else {
            Tooltip.install(node, tooltip);
            INSTALLED.put(node, tooltip);
        }
    }

    public static void installIfAbsent(Node node, String text) {
        if (text == null || text.isBlank() || INSTALLED.containsKey(node)) {
            return;
        }
        if (node instanceof Control control && control.getTooltip() != null) {
            return;
        }
        install(node, text);
    }
}
