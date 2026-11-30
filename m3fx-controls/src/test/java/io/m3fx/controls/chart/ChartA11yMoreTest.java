package io.m3fx.controls.chart;

import static org.junit.jupiter.api.Assertions.assertEquals;

import javafx.application.Platform;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Canvas-drawn charts must expose their data as accessible text; caller text wins. */
class ChartA11yMoreTest {

    @BeforeAll
    static void fx() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException ignored) {
            // already running
        }
    }

    private static <T> T onFx(java.util.concurrent.Callable<T> c) throws Exception {
        java.util.concurrent.CompletableFuture<T> f = new java.util.concurrent.CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                f.complete(c.call());
            } catch (Throwable t) {
                f.completeExceptionally(t);
            }
        });
        return f.get(10, java.util.concurrent.TimeUnit.SECONDS);
    }

    @Test
    void barAndLineAnnounceSeries() throws Exception {
        String[] t = onFx(() -> {
            M3BarChart b = new M3BarChart();
            b.getSeriesList().add(M3DataSeries.of("Visits", 2, 9, 4));
            M3SplineChart l = new M3SplineChart();
            l.getSeriesList().add(M3DataSeries.of("Weight", 80, 79));
            return new String[] {b.getAccessibleText(), l.getAccessibleText()};
        });
        assertEquals("Bar chart, 1 series. Visits: 3 points, low 2, high 9, latest 4", t[0]);
        assertEquals("Line chart, 1 series. Weight: 2 points, low 79, high 80, latest 79", t[1]);
    }

    @Test
    void emptyChartSaysNoData() throws Exception {
        assertEquals("Bar chart, no data", onFx(() -> new M3BarChart().getAccessibleText()));
    }

    @Test
    void radarAnnouncesAxesAndValues() throws Exception {
        String t = onFx(() -> {
            M3RadarChart r = new M3RadarChart("Push", "Pull", "Legs");
            r.getSeriesList().add(M3DataSeries.of("Week 1", 3, 4, 5));
            return r.getAccessibleText();
        });
        assertEquals("Radar chart, axes Push, Pull, Legs. Week 1: Push 3, Pull 4, Legs 5", t);
    }

    @Test
    void funnelAnnouncesStagesAndConversion() throws Exception {
        String t = onFx(() -> {
            M3FunnelChart f = new M3FunnelChart();
            f.getStages().add(new M3FunnelStage("Leads", 100, 0));
            f.getStages().add(new M3FunnelStage("Joined", 25, 0));
            return f.getAccessibleText();
        });
        assertEquals("Funnel chart, 2 stages: Leads 100, Joined 25 (25% of first)", t);
    }

    @Test
    void scatterAnnouncesSeriesAndAxes() throws Exception {
        String t = onFx(() -> {
            M3ScatterPlot p = new M3ScatterPlot();
            M3ScatterSeries s = new M3ScatterSeries("Squat");
            s.getData().add(new M3ScatterPoint(50, 1.0));
            p.getSeriesList().add(s);
            return p.getAccessibleText();
        });
        assertEquals("Scatter plot of Velocity (m/s) against % 1RM (Load). Squat: 1 points", t);
    }

    @Test
    void heatmapAnnouncesPeak() throws Exception {
        String t = onFx(() -> {
            M3Heatmap h = new M3Heatmap();
            h.setValue(4, 12, 0.9);
            return h.getAccessibleText();
        });
        assertEquals("Heatmap, 7 rows by 16 columns, peak Fri 18:00 at 90%, average 0.8%", t);
    }
}
