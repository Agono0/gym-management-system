package io.m3fx.controls.chart;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.canvas.Canvas;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The funnel's visible canvas copy (stage subtext, drop-off line, hover tooltip) must route
 * through {@link M3ChartText} so an embedding app can translate it, the same contract the
 * heatmap's tooltip already follows. This test installs a capturing translator and renders
 * every text path, asserting each library-owned string asks for its key.
 */
class M3FunnelI18nTest {

    private final List<String> requestedKeys = new CopyOnWriteArrayList<>();

    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException ignored) {
            // Toolkit already initialized
        }
        Platform.setImplicitExit(false);
    }

    @AfterEach
    void clearTranslator() {
        M3ChartText.setTranslator(null);
    }

    private static void runOnFx(Runnable action) throws Exception {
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
        if (!latch.await(30, TimeUnit.SECONDS)) {
            throw new AssertionError("FX task timed out");
        }
        if (error[0] != null) {
            throw new AssertionError(error[0]);
        }
    }

    @Test
    void visibleStringsRouteThroughTranslator() throws Exception {
        M3ChartText.setTranslator((key, args) -> {
            requestedKeys.add(key);
            return null; // null -> built-in English fallback, rendering continues
        });
        runOnFx(() -> {
            M3FunnelChart funnel = new M3FunnelChart();
            funnel.getStages().add(new M3FunnelStage("Visits", 1000, 0));
            funnel.getStages().add(new M3FunnelStage("Signups", 600));
            // Resize to the pref size so hover hit-testing uses real geometry.
            funnel.resize(560, 300);

            // Hover the first tier: exercises the tooltip lines and the inter-stage drop-off.
            Canvas canvas;
            try {
                canvas = canvasOf(funnel);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
            double sceneX = canvas.localToScene(0, 0).getX() + 295;
            double sceneY = canvas.localToScene(0, 0).getY() + 50;
            canvas.fireEvent(new MouseEvent(MouseEvent.MOUSE_MOVED, sceneX, sceneY, sceneX, sceneY,
                    MouseButton.NONE, 0, false, false, false, false, false, false, false,
                    true, false, true, null));
        });
        for (String key : List.of(
                "chart.funnel.units",
                "chart.funnel.dropOff",
                "chart.funnel.tooltip.volume",
                "chart.funnel.tooltip.stepConversion",
                "chart.funnel.tooltip.stepDropoff")) {
            assertTrue(requestedKeys.contains(key),
                    "expected translator key " + key + ", got " + requestedKeys);
        }
    }

    @Test
    void unitsWithValueRoutesWhenStageHasValue() throws Exception {
        M3ChartText.setTranslator((key, args) -> {
            requestedKeys.add(key);
            return null;
        });
        runOnFx(() -> {
            M3FunnelChart funnel = new M3FunnelChart();
            funnel.getStages().add(new M3FunnelStage("Paid", 250, 4200));
        });
        assertTrue(requestedKeys.contains("chart.funnel.unitsWithValue"),
                "expected translator key chart.funnel.unitsWithValue, got " + requestedKeys);
    }

    private static Canvas canvasOf(M3FunnelChart funnel) throws Exception {
        java.lang.reflect.Field f = M3FunnelChart.class.getDeclaredField("canvas");
        f.setAccessible(true);
        return (Canvas) f.get(funnel);
    }
}
