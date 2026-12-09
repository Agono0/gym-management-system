package io.m3fx.core.color.quantize;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class QuantizerWuOverflowTest {

    private static final int WHITE = 0xFFFFFFFF;
    private static final int RED = 0xFFFF0000;
    private static final double WHITE_MOMENT_PER_PIXEL = 3.0 * 255.0 * 255.0;
    private static final double RED_MOMENT_PER_PIXEL = 255.0 * 255.0;

    private static double totalMoment(QuantizerWu wu) {
        return wu.moments[QuantizerWu.getIndex(32, 32, 32)];
    }

    @Test
    void momentAccumulationDoesNotOverflowInt() {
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
