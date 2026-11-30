package io.m3fx.controls.chart;

import static org.junit.jupiter.api.Assertions.assertEquals;

import javafx.application.Platform;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Canvas-drawn charts must expose their data as accessible text; caller text wins. */
class ChartA11yTest {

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
    void gaugeAnnouncesTitleValueAndRange() throws Exception {
        String t = onFx(() -> {
            M3GaugeChart g = new M3GaugeChart("Heart rate", 0, 200, "bpm");
            g.setValue(120);
            return g.getAccessibleText();
        });
        assertEquals("Heart rate: 120 bpm, range 0 to 200", t);
    }

    @Test
    void sparklineAnnouncesTrend() throws Exception {
        String t = onFx(() -> M3Sparkline.of(3, 1, 5).getAccessibleText());
        assertEquals("Trend, 3 points, from 3 to 5, low 1, high 5", t);
    }

    @Test
    void donutAnnouncesRings() throws Exception {
        String t = onFx(() -> {
            M3DonutChart d = new M3DonutChart();
            d.addRing("Move", 30, 60, Color.RED);
            d.addRing("Exercise", 20, 30, Color.GREEN);
            return d.getAccessibleText();
        });
        assertEquals("Move 30 of 60, Exercise 20 of 30", t);
    }

    @Test
    void callerTextWinsOverDerived() throws Exception {
        String t = onFx(() -> {
            M3Sparkline s = M3Sparkline.of(1, 2);
            s.setAccessibleText("Weekly visits");
            s.getData().add(9.0);
            return s.getAccessibleText();
        });
        assertEquals("Weekly visits", t);
    }
}
