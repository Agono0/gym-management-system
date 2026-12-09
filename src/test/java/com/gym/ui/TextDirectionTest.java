package com.gym.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javafx.geometry.NodeOrientation;
import org.junit.jupiter.api.Test;

/**
 * A data control follows the text it holds, not the language of the window around it. The record
 * fields on the medical console can hold either script whichever language the console is in, and
 * the wrong direction moves the neutral characters around the value: the stored "O+" drew as "+O",
 * and a phone number or a date does the same.
 */
class TextDirectionTest {

    @Test
    void theFirstLetterDecidesTheDirection() {
        assertTrue(TextDirection.holdsArabic("ربو"));
        assertTrue(TextDirection.holdsArabic("غبار الطلع"));
        assertTrue(TextDirection.holdsArabic("د. منى رشاد"));
        assertFalse(TextDirection.holdsArabic("O+"));
        assertFalse(TextDirection.holdsArabic("Dr. Nabil"));
        assertFalse(TextDirection.holdsArabic("01000000003"));
        assertFalse(TextDirection.holdsArabic("2026-12-09"));
        assertFalse(TextDirection.holdsArabic(""));
        assertFalse(TextDirection.holdsArabic(null));
    }

    /** Leading digits and punctuation are skipped, so the first real letter still decides. */
    @Test
    void leadingNeutralsDoNotDecideIt() {
        assertTrue(TextDirection.holdsArabic("2 - ربو"));
        assertTrue(TextDirection.holdsArabic("  غبار"));
        assertFalse(TextDirection.holdsArabic("+20 100 000 0003"));
    }

    @Test
    void aFieldTakesTheDirectionOfItsValue() {
        javafx.scene.control.Label label = new javafx.scene.control.Label();
        TextDirection.apply(label, "ربو");
        assertEquals(NodeOrientation.RIGHT_TO_LEFT, label.getNodeOrientation());
        TextDirection.apply(label, "O+");
        assertEquals(NodeOrientation.LEFT_TO_RIGHT, label.getNodeOrientation());
        TextDirection.apply(label, null);
        assertEquals(NodeOrientation.LEFT_TO_RIGHT, label.getNodeOrientation());
    }
}
