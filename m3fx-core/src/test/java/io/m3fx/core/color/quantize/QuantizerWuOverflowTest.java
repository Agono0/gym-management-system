package io.m3fx.core.color.quantize;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Regression test for the int-overflow defect in {@link QuantizerWu#constructHistogram} fixed
 * upstream in material-color-utilities: the moment accumulation {@code count * (r*r + g*g + b*b)}
 * must be computed in double because the product exceeds int range for ordinary image sizes.
 *
 * <p>A single distinct color with count above ~11_021 already overflows (255^2 * 3 * 11_022 >
 * Integer.MAX_VALUE); a 128x128 photo has 16_384 pixels. With int math the moment wraps negative
 * and corrupts every variance-driven box split downstream.
 *
 * <p>The sibling hunks of the upstream fix (variance hypotenuse and maximize numerator) are not
 * reachable from package scope ({@code Box} is private); they are locked by byte-parity with the
 * upstream fix instead - the local lines are identical to upstream's corrected lines.
 */
class QuantizerWuOverflowTest {

    private static final int WHITE = 0xFFFFFFFF;
    private static final int RED = 0xFFFF0000;
    private static final double WHITE_MOMENT_PER_PIXEL = 3.0 * 255.0 * 255.0; // 195_075
    private static final double RED_MOMENT_PER_PIXEL = 255.0 * 255.0; // 65_025

    /** The accumulated moment of the whole histogram cube after createMoments. */
    private static double totalMoment(QuantizerWu wu) {
        return wu.moments[QuantizerWu.getIndex(32, 32, 32)];
    }

    @Test
    void momentAccumulationDoesNotOverflowInt() {
        // 12_000 * 195_075 = 2_340_900_000 > Integer.MAX_VALUE (2_147_483_647); int math wraps
        // this to about -1_954_067_296.
        QuantizerWu wu = new QuantizerWu();
        Map<Integer, Integer> pixels = new LinkedHashMap<>();
        pixels.put(WHITE, 12_000);
        wu.constructHistogram(pixels);
        wu.createMoments();
        assertEquals(12_000.0 * WHITE_MOMENT_PER_PIXEL, totalMoment(wu), 1e-3);
    }

    @Test
    void mixedColorMomentsDoNotOverflowInt() {
        QuantizerWu wu = new QuantizerWu();
        Map<Integer, Integer> pixels = new LinkedHashMap<>();
        pixels.put(WHITE, 12_000);
        pixels.put(RED, 9_000);
        wu.constructHistogram(pixels);
        wu.createMoments();
        double expected = 12_000.0 * WHITE_MOMENT_PER_PIXEL + 9_000.0 * RED_MOMENT_PER_PIXEL;
        assertEquals(expected, totalMoment(wu), 1e-3);
    }
}
