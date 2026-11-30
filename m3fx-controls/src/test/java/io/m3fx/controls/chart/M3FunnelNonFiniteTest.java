package io.m3fx.controls.chart;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Non-finite stage counts are treated as 0 and never reach the funnel geometry. */
class M3FunnelNonFiniteTest {

    @BeforeAll
    static void initFx() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException e) {
            latch.countDown();
        }
        assertTrue(latch.await(5, TimeUnit.SECONDS));
    }

    @Test
    void nanAndInfinityBecomeZeroAndFunnelStillRenders() throws Throwable {
        CountDownLatch l = new CountDownLatch(1);
        Throwable[] err = new Throwable[1];
        Platform.runLater(() -> {
            try {
                M3FunnelStage nan = new M3FunnelStage("A", Double.NaN, Double.POSITIVE_INFINITY);
                assertEquals(0.0, nan.getCount());
                assertEquals(0.0, nan.getValue());
                nan.setCount(Double.NEGATIVE_INFINITY);
                assertEquals(0.0, nan.getCount());
                nan.setCount(42);
                assertEquals(42.0, nan.getCount());
                M3FunnelChart chart = new M3FunnelChart();
                chart.getStages().add(new M3FunnelStage("Top", Double.NaN));
                chart.getStages().add(new M3FunnelStage("Next", 10));
                StackPane p = new StackPane(chart);
                new Scene(p, 500, 400);
                p.applyCss();
                p.layout();
                WritableImage im = chart.snapshot(null, null);
                assertEquals(500, (int) im.getWidth());
            } catch (Throwable x) {
                err[0] = x;
            } finally {
                l.countDown();
            }
        });
        assertTrue(l.await(20, TimeUnit.SECONDS));
        if (err[0] != null) {
            throw err[0];
        }
    }
}
