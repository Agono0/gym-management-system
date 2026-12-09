package com.gym.ui;

import javafx.geometry.NodeOrientation;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;

public final class BidiText {

    private BidiText() {
    }

    public static NodeOrientation directionOf(String text) {
        return io.m3fx.controls.common.BidiDirection.of(text);
    }

    public static void apply(Node node, String text) {
        NodeOrientation wanted = directionOf(text);
        if (node != null && wanted != null && node.getNodeOrientation() != wanted) {
            node.setNodeOrientation(wanted);
        }
    }

    public static void applyToValueLabel(Parent card, String text) {
        NodeOrientation wanted = directionOf(text);
        Label label = wanted == null ? null : findValueLabel(card);
        if (label != null && label.getNodeOrientation() != wanted) {
            label.setNodeOrientation(wanted);
        }
    }

    private static Label findValueLabel(Parent parent) {
        if (parent == null) {
            return null;
        }
        for (Node child : parent.getChildrenUnmodifiable()) {
            if (child instanceof Label label && label.getStyleClass().contains("m3-stat-value")) {
                return label;
            }
            if (child instanceof Parent nested) {
                Label found = findValueLabel(nested);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
