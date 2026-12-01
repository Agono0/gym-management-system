package io.m3fx.controls.chart;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The scatter plot's quadrant captions and tooltip prefixes, and the activity calendar's
 * tooltip count/date lines, must route through {@link M3ChartText} like the funnel and heatmap
 * already do, and the calendar's tooltip date must honor the chart locale instead of the JVM
 * default. Installs a capturing translator, renders each tooltip path, and asserts every
 * library-owned string asks for its key.
 */
class M3ScatterActivityI18nTest {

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
    void resetHooks() {
        M3ChartText.setTranslator(null);
        M3ChartText.setLocale(Locale.ENGLISH);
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

    private static Canvas canvasOf(Object control) throws Exception {
        java.lang.reflect.Field f = control.getClass().getDeclaredField("canvas");
        f.setAccessible(true);
        return (Canvas) f.get(control);
    }

    @Test
    void scatterStringsRouteThroughTranslator() throws Exception {
        M3ChartText.setTranslator((key, args) -> {
            requestedKeys.add(key);
            return null; // null -> built-in English fallback, rendering continues
        });
        runOnFx(() -> {
            M3ScatterPlot plot = new M3ScatterPlot();
            plot.resize(560, 300);
            M3ScatterSeries series = new M3ScatterSeries("Squat");
            M3ScatterPoint point = new M3ScatterPoint("Set 1", 0.5, 0.5, 4.0, "felt heavy");
            series.getPoints().add(point);
            plot.getSeriesList().add(series); // triggers render(): quadrant captions
            try {
                Method draw = M3ScatterPlot.class.getDeclaredMethod(
                        "drawTooltip", GraphicsContext.class, double.class, double.class,
                        M3ScatterPoint.class, M3ScatterSeries.class);
                draw.setAccessible(true);
                draw.invoke(plot, canvasOf(plot).getGraphicsContext2D(), 200.0, 100.0, point, series);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        for (String key : List.of(
                "chart.scatter.quadrant.q1",
                "chart.scatter.quadrant.q2",
                "chart.scatter.quadrant.q3",
                "chart.scatter.quadrant.q4",
                "chart.scatter.tooltip.x",
                "chart.scatter.tooltip.y",
                "chart.scatter.tooltip.note")) {
            assertTrue(requestedKeys.contains(key),
                    "expected translator key " + key + ", got " + requestedKeys);
        }
    }

    @Test
    void activityTooltipStringsRouteThroughTranslator() throws Exception {
        M3ChartText.setTranslator((key, args) -> {
            requestedKeys.add(key);
            return null;
        });
        runOnFx(() -> {
            M3ActivityCalendar calendar = new M3ActivityCalendar();
            calendar.resize(720, 160);
            try {
                Method draw = M3ActivityCalendar.class.getDeclaredMethod(
                        "drawTooltip", GraphicsContext.class, double.class, double.class,
                        LocalDate.class, int.class);
                draw.setAccessible(true);
                draw.invoke(calendar, canvasOf(calendar).getGraphicsContext2D(),
                        100.0, 60.0, LocalDate.of(2026, 12, 1), 3);
                draw.invoke(calendar, canvasOf(calendar).getGraphicsContext2D(),
                        100.0, 60.0, LocalDate.of(2026, 12, 2), 0);
                draw.invoke(calendar, canvasOf(calendar).getGraphicsContext2D(),
                        100.0, 60.0, LocalDate.of(2026, 12, 3), 1);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        for (String key : List.of(
                "activity.tooltip.many",
                "activity.tooltip.none",
                "activity.tooltip.one")) {
            assertTrue(requestedKeys.contains(key),
                    "expected translator key " + key + ", got " + requestedKeys);
        }
    }

    @Test
    void activityTooltipDateUsesChartLocaleNotJvmDefault() {
        // French day/month names only appear when the chart locale is applied; the bare
        // pattern formatter falls back to the JVM default (English in CI).
        M3ChartText.setLocale(Locale.FRENCH);
        LocalDate date = LocalDate.of(2026, 12, 1);
        String rendered = M3ActivityCalendar.tooltipDateText(date);
        assertEquals(date.format(java.time.format.DateTimeFormatter
                        .ofPattern("EEEE, MMM d, yyyy", Locale.FRENCH)), rendered);
        assertNotEquals(date.format(java.time.format.DateTimeFormatter
                        .ofPattern("EEEE, MMM d, yyyy", Locale.ENGLISH)), rendered);
    }

    @Test
    void scatterTooltipGrowsToFitLongNote() {
        // The old fixed 150x58 box clipped translations and drew the note over the X line;
        // the box must be measured from its content and tall enough for the note's own row.
        javafx.scene.text.Font titleFont = javafx.scene.text.Font.font(
                "System", javafx.scene.text.FontWeight.BOLD, 10);
        javafx.scene.text.Font lineFont = javafx.scene.text.Font.font(
                "System", javafx.scene.text.FontWeight.NORMAL, 10);
        String longNote = "Note: une note tres longue qui depassait l'ancienne boite";
        double[] box = M3ScatterPlot.tooltipBoxSize(
                "Set 1", "X: 0.50 kg", "Y: 0.50 m/s", longNote, titleFont, lineFont);
        assertTrue(box[0] > 150.0, "tooltip should widen past the old 150px for a long note, got " + box[0]);
        assertTrue(box[1] > 58.0, "tooltip should grow a line for the note, got " + box[1]);

        double[] noNote = M3ScatterPlot.tooltipBoxSize(
                "Set 1", "X: 0.50 kg", "Y: 0.50 m/s", "", titleFont, lineFont);
        assertTrue(noNote[0] < box[0], "box without a note should be narrower");
        assertEquals(58.0, noNote[1], "box without a note keeps the three-line height");
    }
}
