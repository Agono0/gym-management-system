package com.gym.ui;

import javafx.geometry.NodeOrientation;
import javafx.scene.Node;

/**
 * Points a control at the direction of the text it is holding, instead of the direction of the
 * window around it.
 *
 * <p>A member's conditions, a doctor's name or a note can be written in Arabic or in Latin, and
 * the app runs in both languages, so a data control that inherits the window's direction draws the
 * other script at the wrong end of the field and moves the neutral characters around it: the stored
 * "O+" came out as "+O" in an Arabic paragraph, and a date or a phone number loses its shape in the
 * same way. The fix is per control and per value, applied wherever the value is written.
 *
 * <p>Only for controls that hold data alone. A sentence with data inside it (the profile's medical
 * summary, the injury line) keeps the window's direction: flipping the whole label puts its segments
 * in the wrong order, and bidi isolates are not an option here because this JavaFX build draws the
 * isolate characters as empty boxes.
 */
public final class TextDirection {

    private TextDirection() {
    }

    /**
     * Sets the node's orientation from the first letter of the text it holds.
     *
     * @param node the control that displays the value
     * @param text the value itself, not the copy around it
     */
    public static void apply(Node node, String text) {
        if (node == null) {
            return;
        }
        node.setNodeOrientation(holdsArabic(text)
                ? NodeOrientation.RIGHT_TO_LEFT : NodeOrientation.LEFT_TO_RIGHT);
    }

    /**
     * Whether the first letter of the text is Arabic or Hebrew. Digits, spaces and punctuation are
     * skipped, so a phone number, a date or "O+" answers Latin and stays left to right.
     */
    public static boolean holdsArabic(String text) {
        if (text == null) {
            return false;
        }
        for (int index = 0; index < text.length(); ) {
            int codePoint = text.codePointAt(index);
            if (Character.isLetter(codePoint)) {
                return isRightToLeftLetter(codePoint);
            }
            index += Character.charCount(codePoint);
        }
        return false;
    }

    /** The Arabic and Hebrew letter blocks, by range so the answer does not depend on a JDK's
     *  block constants. */
    private static boolean isRightToLeftLetter(int codePoint) {
        return (codePoint >= 0x0600 && codePoint <= 0x06FF)     // Arabic
                || (codePoint >= 0x0750 && codePoint <= 0x077F) // Arabic Supplement
                || (codePoint >= 0x08A0 && codePoint <= 0x08FF) // Arabic Extended-A
                || (codePoint >= 0xFB50 && codePoint <= 0xFDFF) // Arabic Presentation Forms-A
                || (codePoint >= 0xFE70 && codePoint <= 0xFEFF) // Arabic Presentation Forms-B
                || (codePoint >= 0x0590 && codePoint <= 0x05FF); // Hebrew
    }
}
