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

    /**
     * Interaction regression: with unequal-length series, hovering the plot's right edge must
     * resolve EVERY series' own last point - so the second series reports the sample that
     * actually lives at that X (47), not its same-index sample (23) from mid-plot.
     */
    @org.junit.jupiter.api.Test
    void crosshairResolvesEachSeriesOnItsOwnScale() {
        M3SplineChart chart = new M3SplineChart();
        M3DataSeries first = new M3DataSeries("first");
        for (double v : new double[] {10, 30, 15, 55}) {
            first.getData().add(new M3DataPoint("x", v));
        }
        M3DataSeries second = new M3DataSeries("second");
        for (int i = 0; i < 8; i++) {
            second.getData().add(new M3DataPoint("p" + i, 5 + i * 6));
        }
        chart.getSeriesList().addAll(first, second);

        int[] atEnd = chart.crosshairIndices(476, PAD_LEFT, PLOT_W);
        assertEquals(3, atEnd[0], "first series: 4 points, right edge is index 3");
        assertEquals(7, atEnd[1], "second series: 8 points, right edge is its own index 7");
        assertEquals(47.0, second.getData().get(atEnd[1]).getValue(),
                "tooltip must report the sample at the cursor's X");

        int[] atStart = chart.crosshairIndices(44, PAD_LEFT, PLOT_W);
        assertEquals(0, atStart[0]);
        assertEquals(0, atStart[1]);
        assertEquals(5.0, second.getData().get(atStart[1]).getValue());
    }
}
