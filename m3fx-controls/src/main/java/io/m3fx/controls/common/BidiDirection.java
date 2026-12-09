package io.m3fx.controls.common;

import javafx.geometry.NodeOrientation;

/**
 * Direction for data a control displays, read from the data itself.
 *
 * <p>Copy is written once and knows its own language. Data does not: a member name may be
 * Arabic in an English session or Latin in an Arabic one. A label that keeps the page's
 * direction draws such a value with its punctuation on the wrong side, the way an Arabic name
 * ending in a full stop reads as "هالة سمير. د" inside an LTR card.
 *
 * <p>The direction comes from the first strong character: the first Arabic letter makes the run
 * right-to-left, the first Latin letter makes it left-to-right. Text with no strong character,
 * digits and punctuation only, yields {@code null} so the caller leaves the control as it was.
 * Nothing is added to the text, so a value read back from the control is exactly what was set.
 */
public final class BidiDirection {

    private BidiDirection() {
    }

    /** The direction the text calls for, or {@code null} when it carries no strong character. */
    public static NodeOrientation of(String text) {
        if (text == null) {
            return null;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            byte direction = Character.getDirectionality(c);
            if (direction == Character.DIRECTIONALITY_RIGHT_TO_LEFT
                    || direction == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC) {
                return NodeOrientation.RIGHT_TO_LEFT;
            }
            if (direction == Character.DIRECTIONALITY_LEFT_TO_RIGHT) {
                return NodeOrientation.LEFT_TO_RIGHT;
            }
        }
        return null;
    }
}
