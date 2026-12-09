package io.m3fx.controls.chart;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * A series with a single sample is still data: the chart draws its point instead of dropping the
 * row (the Progress trajectory falls back to the latest reading when the chosen window holds one).
 */
class M3SplineSinglePointTest {

    @BeforeAll
    static void initFx() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException alreadyRunning) {
            latch.countDown();
        }
        assertTrue(latch.await(5, TimeUnit.SECONDS), "JavaFX failed to initialize");
    }

    private static void runOnFx(Runnable action) throws Throwable {
        CountDownLatch latch = new CountDownLatch(1);
        Throwable[] error = new Throwable[1];
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable t) {
                error[0] = t;
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(5, TimeUnit.SECONDS), "FX task timed out");
        if (error[0] != null) {
            throw error[0];
        }
    }

    @Test
    void singleSampleIsDrawn() throws Throwable {
        runOnFx(() -> {
            M3SplineChart chart = new M3SplineChart();
            chart.getSeriesList().add(M3DataSeries.of("Weight (kg)", 82.0));
            chart.resize(400, 260);
            chart.layout();
            assertEquals(1, chart.drawnPointsForTesting);
        });
    }

    @Test
    void everyPointOfALongerSeriesIsDrawn() throws Throwable {
        runOnFx(() -> {
            M3SplineChart chart = new M3SplineChart();
            chart.getSeriesList().add(M3DataSeries.of("Weight (kg)", 80.0, 81.5, 79.0));
            chart.resize(400, 260);
            chart.layout();
            assertEquals(3, chart.drawnPointsForTesting);
        });
    }

    @Test
    void emptyChartDrawsNothing() throws Throwable {
        runOnFx(() -> {
            M3SplineChart chart = new M3SplineChart();
            chart.resize(400, 260);
            chart.layout();
            assertEquals(0, chart.drawnPointsForTesting);
        });
    }
}
