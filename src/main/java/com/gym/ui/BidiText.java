package com.gym.ui;

import javafx.geometry.NodeOrientation;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;

/**
 * Direction for data, not for copy.
 *
 * <p>Copy is written once and the bundle knows what language it is in. Data is whatever the
 * record holds: a member name may be Arabic in an English session, a clinic name Latin in an
 * Arabic one. A control that keeps the page's direction draws such a value with its punctuation
 * on the wrong side, the way an Arabic name ending in a full stop reads as "هالة سمير. د" inside
 * an LTR card. These helpers point a control at the direction of the text it is showing, so the
 * value reads correctly whichever script the record happens to carry.
 *
 * <p>The direction is read from the first strong character: the first letter that is Arabic
 * makes the run right-to-left, the first Latin letter makes it left-to-right. Text with no
 * strong character, digits and punctuation only, leaves the control as it was. Nothing is added
 * to the text itself, so a value saved from the control is exactly what the user typed.
 */
public final class BidiText {

    private BidiText() {
    }

    /** The direction the text calls for, or {@code null} when it carries no strong character. */
    public static NodeOrientation directionOf(String text) {
        return io.m3fx.controls.common.BidiDirection.of(text);
    }

    /** Points {@code node} at the direction of {@code text}; leaves it alone when text has none. */
    public static void apply(Node node, String text) {
        NodeOrientation wanted = directionOf(text);
        if (node != null && wanted != null && node.getNodeOrientation() != wanted) {
            node.setNodeOrientation(wanted);
        }
    }

    /**
     * Points the value label inside a composite card at the direction of the value it shows.
     * The m3fx stat card draws its value in a label it does not expose, so the label is found by
     * the style class the card gives it; a card with no such label is left alone.
     */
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
