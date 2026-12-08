package io.m3fx.controls.css;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.core.token.ElevationLevel;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Pins m3fx.css rule blocks to Material Web v2.5.0 tokens (md.comp.switch, filter-chip,
 * assist-chip, slider, fab, menu, elevated-button). Plain text assertions; no toolkit.
 */
class ControlsCssSpecTest {

    private static final String P = "-md-sys-color-";

    // ---- switch (md.comp.switch) ----

    @Test
    void switchHoverAndFocusKeepOutlineStroke() {
        assertEquals(P + "outline", CssBlocks.value(".m3-switch:hover .m3-switch-track", "-fx-stroke"));
        assertEquals(P + "outline", CssBlocks.value(".m3-switch:focused .m3-switch-track", "-fx-stroke"));
    }

    @Test
    void switchHandleColorsOnInteraction() {
        for (String st : new String[] {"hover", "focused", "pressed"}) {
            assertEquals(P + "on-surface-variant",
                    CssBlocks.value(".m3-switch:" + st + " .m3-switch-thumb", "-fx-fill"), st);
            assertEquals(P + "primary-container",
                    CssBlocks.value(".m3-switch:selected:" + st + " .m3-switch-thumb", "-fx-fill"), st);
        }
    }

    // ---- slider track roles (md.comp.slider: active primary, inactive secondary-container) ----

    @Test
    void sliderTrackUsesBothTrackTokens() {
        assertEquals(P + "secondary-container", CssBlocks.value(".m3-slider .track", "-fx-background-color"));
        assertEquals(P + "primary",
                CssBlocks.value(".m3-slider-active-track", "-fx-background-color"));
        assertEquals(P + "on-surface-a12",
                CssBlocks.value(".m3-slider:disabled .m3-slider-active-track", "-fx-background-color"));
    }

    // ---- button focus indicator (md.comp.button: secondary, 3dp, 2dp offset) ----

    @Test
    void buttonFocusIndicatorUsesSecondaryAtThreeDp() {
        assertEquals(P + "secondary",
                CssBlocks.value(".m3-button:focus-visible .m3-button-focus-ring", "-fx-border-color"));
        assertEquals("3px", CssBlocks.value(".m3-button-focus-ring", "-fx-border-width"));
        // The ring node is inset -5px with a 3px border, so it clears the container by 2px.
        assertEquals("25px", CssBlocks.value(".m3-button-focus-ring", "-fx-border-radius"));
    }

    @Test
    void switchDisabledColors() {
        assertEquals(P + "surface", CssBlocks.value(".m3-switch:selected:disabled .m3-switch-thumb", "-fx-fill"));
        assertEquals(P + "on-surface-a38", CssBlocks.value(".m3-switch:disabled .m3-switch-thumb", "-fx-fill"));
        assertEquals(P + "surface-container-highest",
                CssBlocks.value(".m3-switch:disabled .m3-switch-track", "-fx-fill"));
        assertEquals(P + "on-surface-a12", CssBlocks.value(".m3-switch:disabled .m3-switch-track", "-fx-stroke"));
        assertEquals(P + "on-surface-a12",
                CssBlocks.value(".m3-switch:selected:disabled .m3-switch-track", "-fx-fill"));
    }

    // ---- segmented button ----

    @Test
    void segmentedSelectedHoverDoesNotSquareThePillEnds() {
        assertEquals("0, 0", CssBlocks.value(".m3-segmented-segment:selected:hover", "-fx-background-radius"));
        assertEquals("19 0 0 19, 19 0 0 19",
                CssBlocks.value(".m3-segmented-first:selected:hover", "-fx-background-radius"));
        assertEquals("0 19 19 0, 0 19 19 0",
                CssBlocks.value(".m3-segmented-last:selected:hover", "-fx-background-radius"));
    }

    @Test
    void segmentedFocusedSelectedKeepsContainerUnderLayer() {
        assertEquals(P + "on-secondary-container-a10, " + P + "secondary-container",
                CssBlocks.value(".m3-segmented-segment:selected:focused", "-fx-background-color"));
        assertEquals("19 0 0 19, 19 0 0 19",
                CssBlocks.value(".m3-segmented-first:selected:focused", "-fx-background-radius"));
        assertEquals("0 19 19 0, 0 19 19 0",
                CssBlocks.value(".m3-segmented-last:selected:focused", "-fx-background-radius"));
    }

    // ---- chips ----

    @Test
    void selectedDisabledChipKeepsFilledContainer() {
        assertEquals(P + "on-surface-a12", CssBlocks.value(".m3-chip:selected:disabled", "-fx-background-color"));
        assertEquals("transparent", CssBlocks.value(".m3-chip:selected:disabled", "-fx-border-color"));
    }

    @Test
    void assistChipIsElevatedWithoutOutline() {
        assertEquals("transparent", CssBlocks.value(".m3-chip-assist", "-fx-border-color"));
        assertNotNull(CssBlocks.value(".m3-chip-assist", "-fx-effect"));
    }

    @Test
    void suggestionChipIsTheElevatedVariantAndActiveNavLabelIsSecondary() {
        // SuggestionChipTokens: ElevatedContainerColor surface-container-low, elevation level 1,
        // LabelTextColor on-surface-variant.
        assertEquals(P + "surface-container-low",
                CssBlocks.value(".m3-chip-suggestion", "-fx-background-color"));
        assertEquals(P + "on-surface-variant",
                CssBlocks.value(".m3-chip-suggestion", "-fx-text-fill"));
        assertEquals("transparent", CssBlocks.value(".m3-chip-suggestion", "-fx-border-color"));
        assertNotNull(CssBlocks.value(".m3-chip-suggestion", "-fx-effect"));
        // NavigationBarTokens.ItemActiveLabelTextColor is secondary.
        assertEquals(P + "secondary",
                CssBlocks.value(".m3-navigation-item:selected .m3-navigation-label", "-fx-text-fill"));
    }

    // ---- slider ----

    @Test
    void disabledSliderDimsPartsNotTheWholeNode() {
        assertEquals("1", CssBlocks.value(".m3-slider:disabled", "-fx-opacity"));
        assertEquals(P + "on-surface-a12", CssBlocks.value(".m3-slider:disabled .track", "-fx-background-color"));
        assertEquals(P + "on-surface-a38", CssBlocks.value(".m3-slider:disabled .thumb", "-fx-background-color"));
    }

    // ---- elevation ----

    private record Shadow(double radius, double offsetY, double alpha) {}

    private static Shadow shadow(String selector) {
        String v = CssBlocks.value(selector, "-fx-effect");
        assertNotNull(v, selector);
        Matcher m = Pattern.compile(
                        "dropshadow\\(gaussian,\\s*-md-sys-color-shadow-a(\\d+),\\s*([\\d.]+),\\s*[\\d.]+,\\s*[\\d.]+,\\s*([\\d.]+)\\)")
                .matcher(v);
        assertTrue(m.matches(), v);
        return new Shadow(Double.parseDouble(m.group(2)), Double.parseDouble(m.group(3)),
                Integer.parseInt(m.group(1)) / 100.0);
    }

    private static void assertLevel(ElevationLevel l, String selector) {
        Shadow s = shadow(selector);
        double alpha = l.toEffect(javafx.scene.paint.Color.BLACK).getColor().getOpacity();
        var e = l.toEffect(javafx.scene.paint.Color.BLACK);
        assertEquals(e.getRadius(), s.radius(), selector + " radius");
        assertEquals(e.getOffsetY(), s.offsetY(), selector + " offsetY");
        assertEquals(alpha, s.alpha(), 1e-6, selector + " alpha");
    }

    @Test
    void fabAndMenuShadowsMatchElevationLevels() {
        assertLevel(ElevationLevel.LEVEL3, ".m3-fab");
        assertLevel(ElevationLevel.LEVEL4, ".m3-fab:hover");
        assertLevel(ElevationLevel.LEVEL2, ".m3-menu");
    }

    @Test
    void elevatedButtonBackgroundHasNoSecondShadow() {
        assertNull(CssBlocks.value(".m3-button-elevated .m3-button-bg", "-fx-effect"));
        assertNull(CssBlocks.value(".m3-button-elevated:hover .m3-button-bg", "-fx-effect"));
        assertFalse(CssBlocks.blocks(".m3-button-elevated .m3-button-bg").isEmpty());
    }

    // ---- focus indicator (md.sys.color.secondary, 3dp) on every control that had primary ----

    @Test
    void focusIndicatorsUseSecondaryNotPrimary() {
        // md.comp.<component>.focus.indicator.color -> md.sys.color.secondary
        String[][] rings = {
            {".m3-icon-button:focus-visible .m3-icon-button-focus-ring", "-fx-border-color"},
            {".m3-chip:focus-visible .m3-chip-focus-ring", "-fx-border-color"},
            {".m3-fab:focus-visible", "-fx-border-color"},
            {".m3-card:focus-visible .m3-card-focus-ring", "-fx-border-color"},
            {".m3-checkbox:focus-visible .box", "-fx-border-color"},
            {".m3-radio:focus-visible .radio", "-fx-border-color"},
            {".m3-switch:focus-visible .m3-switch-focus-ring", "-fx-border-color"},
        };
        for (String[] ring : rings) {
            assertEquals(P + "secondary", CssBlocks.value(ring[0], ring[1]), ring[0]);
        }
    }

    @Test
    void focusRingsAreThreeDpAndOutsideTheContainer() {
        // md.sys.state.focus-indicator.thickness 3dp, outer-offset 2dp: ring nodes for the icon
        // button and chip, negative border insets for the FAB.
        for (String sel : new String[] {".m3-icon-button-focus-ring", ".m3-chip-focus-ring",
                ".m3-card-focus-ring", ".m3-switch-focus-ring"}) {
            assertEquals("3px", CssBlocks.value(sel, "-fx-border-width"), sel);
        }
        assertEquals("3px", CssBlocks.value(".m3-fab:focus-visible", "-fx-border-width"));
        assertEquals("-5px", CssBlocks.value(".m3-fab:focus-visible", "-fx-border-insets"));
        assertEquals("3px", CssBlocks.value(".m3-checkbox:focus-visible .box", "-fx-border-width"));
        assertEquals("3px", CssBlocks.value(".m3-radio:focus-visible .radio", "-fx-border-width"));
    }

    @Test
    void clickableCardFocusDoesNotResizeTheCard() {
        // The indicator is its own node 5dp outside the card, so focusing a card changes neither
        // its border nor its bounds. It used to be a 2px border painted on the card's own edge,
        // which is why this test used to pin the width at 2px instead.
        assertEquals("3px", CssBlocks.value(".m3-card-focus-ring", "-fx-border-width"));
        assertNull(CssBlocks.value(".m3-card:clickable:focus-visible", "-fx-border-width"),
                "the card itself must not carry a focus border");
    }
}
