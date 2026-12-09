package io.m3fx.controls.css;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import io.m3fx.controls.button.ButtonShape;
import io.m3fx.controls.button.ButtonSize;
import io.m3fx.controls.iconbutton.IconButtonShape;
import io.m3fx.controls.iconbutton.IconButtonSize;
import io.m3fx.controls.internal.M3Fonts;
import io.m3fx.core.token.TypeRole;
import org.junit.jupiter.api.Test;

class ButtonSizeCssTest {

    private static String sel(String styleClass) {
        return "." + styleClass;
    }

    private static double px(String selector, String prop) {
        String v = CssBlocks.value(selector, prop);
        assertNotNull(v, "no " + prop + " for " + selector);
        return Double.parseDouble(v.replace("px", "").trim());
    }

    private static String face(String selector) {
        String v = CssBlocks.value(selector, "-fx-font-family");
        return v == null ? null : v.replace("\"", "").trim();
    }

    private static String faceFor(int weight) {
        return switch (weight) {
            case 400 -> M3Fonts.LATIN_REGULAR;
            case 500 -> M3Fonts.LATIN_MEDIUM;
            case 700 -> M3Fonts.LATIN_BOLD;
            default -> throw new IllegalArgumentException("unmapped weight " + weight);
        };
    }

    private static String arabicFor(String latin) {
        return switch (latin) {
            case M3Fonts.LATIN_REGULAR -> M3Fonts.ARABIC_REGULAR;
            case M3Fonts.LATIN_MEDIUM -> M3Fonts.ARABIC_MEDIUM;
            case M3Fonts.LATIN_BOLD -> M3Fonts.ARABIC_BOLD;
            default -> throw new IllegalArgumentException("unmapped face " + latin);
        };
    }


    @Test
    void everyButtonSizeHasItsHeight() {
        for (ButtonSize s : ButtonSize.values()) {
            assertEquals(s.height(), px(sel(s.styleClass()), "-fx-min-height"), 0.001,
                    s.styleClass() + " height");
        }
    }

    @Test
    void everyButtonSizeHasItsPaddingAndIconGap() {
        for (ButtonSize s : ButtonSize.values()) {
            String content = sel(s.styleClass()) + " .m3-button-content";
            String padding = CssBlocks.value(content, "-fx-padding");
            assertNotNull(padding, "no padding for " + content);
            String[] parts = padding.trim().split("\\s+");
            assertEquals(4, parts.length, content + " padding should be four sides: " + padding);
            assertEquals(s.leadingSpace(), Double.parseDouble(parts[1].replace("px", "")), 0.001,
                    content + " leading space");
            assertEquals(s.trailingSpace(), Double.parseDouble(parts[3].replace("px", "")), 0.001,
                    content + " trailing space");
            assertEquals(s.iconLabelSpace(), px(content, "-fx-spacing"), 0.001,
                    content + " icon-label gap");
        }
    }

    @Test
    void everyButtonSizeHasItsLabelRole() {
        for (ButtonSize s : ButtonSize.values()) {
            String label = sel(s.styleClass()) + " .m3-button-label";
            TypeRole role = s.labelRole();
            assertEquals(role.size(), px(label, "-fx-font-size"), 0.001, label + " size");
            assertEquals(faceFor(role.weight()), face(label), label + " face");
            assertEquals(arabicFor(faceFor(role.weight())), face(".root.rtl " + label),
                    label + " needs its Arabic face for RTL");
        }
    }

    @Test
    void everyButtonSizeHasItsRestingPressedAndSquareCorner() {
        for (ButtonSize s : ButtonSize.values()) {
            String bg = sel(s.styleClass()) + " .m3-button-bg";
            assertEquals(s.roundCorner(), px(bg, "-fx-background-radius"), 0.001, bg + " round corner");
            assertEquals(s.roundCorner(), px(bg, "-fx-border-radius"), 0.001, bg + " round border corner");

            String pressed = sel(s.styleClass()) + ":pressed .m3-button-bg";
            assertEquals(s.pressedCorner(), px(pressed, "-fx-background-radius"), 0.001,
                    pressed + " pressed corner");
            String keyArmed = sel(s.styleClass()) + ":key-armed .m3-button-bg";
            assertEquals(s.pressedCorner(), px(keyArmed, "-fx-background-radius"), 0.001,
                    keyArmed + " keyboard press corner");

            String square = sel(ButtonShape.SQUARE.styleClass()) + sel(s.styleClass()) + " .m3-button-bg";
            assertEquals(s.squareCorner(), px(square, "-fx-background-radius"), 0.001,
                    square + " square corner");
        }
    }

    @Test
    void everyButtonSizeHasItsOutlinedBorderWidth() {
        for (ButtonSize s : ButtonSize.values()) {
            String outlined = sel(s.styleClass()) + ".m3-button-outlined .m3-button-bg";
            assertEquals(s.outlineWidth(), px(outlined, "-fx-border-width"), 0.001,
                    outlined + " outline width");
        }
    }


    @Test
    void everyIconButtonSizeHasItsRestingPressedAndSquareCorner() {
        for (IconButtonSize s : IconButtonSize.values()) {
            String bg = sel(s.styleClass()) + " .m3-icon-button-bg";
            assertEquals(s.containerSize() / 2, px(bg, "-fx-background-radius"), 0.001,
                    bg + " round corner");

            String pressed = sel(s.styleClass()) + ":pressed .m3-icon-button-bg";
            assertEquals(s.pressedCorner(), px(pressed, "-fx-background-radius"), 0.001,
                    pressed + " pressed corner");

            String square = sel(IconButtonShape.SQUARE.styleClass()) + sel(s.styleClass())
                    + " .m3-icon-button-bg";
            assertEquals(s.squareCorner(), px(square, "-fx-background-radius"), 0.001,
                    square + " square corner");
        }
    }

    @Test
    void everyIconButtonSizeHasItsOutlinedBorderWidth() {
        for (IconButtonSize s : IconButtonSize.values()) {
            String outlined = sel(s.styleClass()) + ".m3-icon-button-outlined .m3-icon-button-bg";
            assertEquals(s.outlineWidth(), px(outlined, "-fx-border-width"), 0.001,
                    outlined + " outline width");
        }
    }


    @Test
    void theDefaultStepsKeepTheShippedGeometry() {
        assertEquals(40, ButtonSize.SMALL.height(), 0.001);
        assertEquals(20, ButtonSize.SMALL.roundCorner(), 0.001);
        assertEquals(20, ButtonSize.SMALL.iconSize(), 0.001);
        assertEquals(14, ButtonSize.SMALL.labelRole().size(), 0.001);
        assertEquals(8, ButtonSize.SMALL.iconLabelSpace(), 0.001);
        assertEquals(40, IconButtonSize.SMALL.containerSize(), 0.001);
        assertEquals(40, IconButtonSize.SMALL.containerWidth(null), 0.001);
        assertEquals(24, IconButtonSize.SMALL.iconSize(), 0.001);
    }
}
