package io.m3fx.controls.chart;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * Crosshair regression: the nearest-point index must come from the FIRST series' geometry.
 * Before the fix the index was tracked per series inside the render loop, so the longest
 * series (iterated last) won and unequal-length series highlighted the wrong point.
 */
class M3SplineNearestIndexTest {

    private static final double PAD_LEFT = 44.0;
    private static final double PLOT_W = 412.0;

    @Test
    void picksClosestPointOnSharedIndexScale() {
        // 4 points at x = 44, 181.33, 318.67, 456
        assertEquals(0, M3SplineChart.nearestIndex(50, PAD_LEFT, PLOT_W, 4));
        assertEquals(1, M3SplineChart.nearestIndex(185, PAD_LEFT, PLOT_W, 4));
        assertEquals(3, M3SplineChart.nearestIndex(455, PAD_LEFT, PLOT_W, 4));
    }

    @Test
    void unequalLengthSeriesKeepsFirstSeriesIndex() {
        // Regression: with a 4-point first series and an 8-point second series, hovering the
        // last point must resolve to index 3 (first-series scale), never 7 (last-series scale).
        assertEquals(3, M3SplineChart.nearestIndex(455, PAD_LEFT, PLOT_W, 4));
        assertEquals(7, M3SplineChart.nearestIndex(455, PAD_LEFT, PLOT_W, 8),
                "sanity: the old last-series-wins behavior would have produced this");
    }

    @Test
    void twoPointSeriesStillResolves() {
        assertEquals(0, M3SplineChart.nearestIndex(10, PAD_LEFT, PLOT_W, 2));
        assertEquals(1, M3SplineChart.nearestIndex(9999, PAD_LEFT, PLOT_W, 2));
    }
}
