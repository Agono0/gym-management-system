package io.m3fx.controls.button;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.m3fx.core.token.TypeScale;
import org.junit.jupiter.api.Test;

/**
 * Pins the {@link ButtonSize} table to the M3 Expressive button token sets.
 *
 * <p>The numbers are the generated androidx.compose.material3 values
 * ({@code ButtonXSmallTokens}, {@code ButtonSmallTokens}, {@code ButtonMediumTokens},
 * {@code ButtonLargeTokens}, {@code ButtonXLargeTokens}, material3 1.5.0) transcribed into
 * {@code docs/SPEC_NOTES/button-sizes.md}. They are restated here so a change to the enum has to
 * be a deliberate spec change, not a quiet edit.
 */
class ButtonSizeTest {

    /** height, icon, leading, trailing, icon-label gap, label size, square corner, pressed corner, outline. */
    private static final double[][] SPEC = {
        // xs
        {32, 20, 12, 12, 4, 14, 12, 8, 1},
        // s
        {40, 20, 16, 16, 8, 14, 12, 8, 1},
        // m
        {56, 24, 24, 24, 8, 16, 16, 12, 1},
        // l
        {96, 32, 48, 48, 12, 24, 28, 16, 2},
        // xl
        {136, 40, 64, 64, 16, 32, 28, 16, 3}
    };

    @Test
    void everyStepCarriesItsTokenMetrics() {
        ButtonSize[] steps = ButtonSize.values();
        assertEquals(SPEC.length, steps.length, "five Expressive size steps");
        for (int i = 0; i < steps.length; i++) {
            ButtonSize s = steps[i];
            double[] spec = SPEC[i];
            String name = s.name();
            assertEquals(spec[0], s.height(), 0.001, name + " height");
            assertEquals(spec[1], s.iconSize(), 0.001, name + " icon size");
            assertEquals(spec[2], s.leadingSpace(), 0.001, name + " leading space");
            assertEquals(spec[3], s.trailingSpace(), 0.001, name + " trailing space");
            assertEquals(spec[4], s.iconLabelSpace(), 0.001, name + " icon-label gap");
            assertEquals(spec[5], s.labelRole().size(), 0.001, name + " label role size");
            assertEquals(spec[6], s.squareCorner(), 0.001, name + " square corner");
            assertEquals(spec[7], s.pressedCorner(), 0.001, name + " pressed corner");
            assertEquals(spec[8], s.outlineWidth(), 0.001, name + " outline width");
        }
    }

    @Test
    void roundCornerIsHalfTheHeight() {
        for (ButtonSize s : ButtonSize.values()) {
            assertEquals(s.height() / 2, s.roundCorner(), 0.001,
                    s.name() + " is corner-full, so the radius is half its height");
        }
    }

    @Test
    void labelRolePerStep() {
        assertEquals(TypeScale.LABEL_LARGE, ButtonSize.EXTRA_SMALL.labelRole());
        assertEquals(TypeScale.LABEL_LARGE, ButtonSize.SMALL.labelRole());
        assertEquals(TypeScale.TITLE_MEDIUM, ButtonSize.MEDIUM.labelRole());
        assertEquals(TypeScale.HEADLINE_SMALL, ButtonSize.LARGE.labelRole());
        assertEquals(TypeScale.HEADLINE_LARGE, ButtonSize.EXTRA_LARGE.labelRole());
    }

    @Test
    void styleClassesFollowTheSuffix() {
        assertEquals("m3-button-size-xs", ButtonSize.EXTRA_SMALL.styleClass());
        assertEquals("m3-button-size-s", ButtonSize.SMALL.styleClass());
        assertEquals("m3-button-size-m", ButtonSize.MEDIUM.styleClass());
        assertEquals("m3-button-size-l", ButtonSize.LARGE.styleClass());
        assertEquals("m3-button-size-xl", ButtonSize.EXTRA_LARGE.styleClass());
    }
}
