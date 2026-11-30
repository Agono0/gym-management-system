package io.m3fx.controls.chart;

import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.controls.M3Stylesheets;
import io.m3fx.controls.internal.ThemeColors;
import io.m3fx.core.theme.ColorRole;
import io.m3fx.core.theme.M3Theme;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Empty (zero) heatmap cells stay visible against the surface in light and dark. */
class M3HeatmapZeroCellContrastTest {

    private static final double MIN_CONTRAST = 1.5;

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

    private static double lum(Color c) {
        java.util.function.DoubleUnaryOperator f =
                v -> v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
        return 0.2126 * f.applyAsDouble(c.getRed()) + 0.7152 * f.applyAsDouble(c.getGreen())
                + 0.0722 * f.applyAsDouble(c.getBlue());
    }

    private static double contrast(Color a, Color b) {
        double x = lum(a);
        double y = lum(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }

    @Test
    void zeroCellsContrastWithSurface() throws Throwable {
        CountDownLatch l = new CountDownLatch(1);
        Throwable[] err = new Throwable[1];
        Platform.runLater(() -> {
            try {
                for (boolean dark : new boolean[] {false, true}) {
                    M3Heatmap map = new M3Heatmap();
                    map.setDimensions(4, 6);
                    StackPane p = new StackPane(map);
                    Scene s = new Scene(p, 480, 320);
                    M3Stylesheets.applyTo(s, M3Theme.baseline(dark));
                    for (int k = 0; k < 3; k++) {
                        p.applyCss();
                        p.layout();
                    }
                    Canvas canvas = null;
                    for (Node n : map.lookupAll("*")) {
                        if (n instanceof Canvas c) {
                            canvas = c;
                        }
                    }
                    WritableImage im = canvas.snapshot(null, null);
                    PixelReader pr = im.getPixelReader();
                    Map<Integer, Integer> counts = new HashMap<>();
                    for (int y = 0; y < (int) im.getHeight(); y++) {
                        for (int x = 0; x < (int) im.getWidth(); x++) {
                            int argb = pr.getArgb(x, y);
                            if ((argb >>> 24) == 255) {
                                counts.merge(argb, 1, Integer::sum);
                            }
                        }
                    }
                    int best = counts.entrySet().stream().max(Map.Entry.comparingByValue()).get().getKey();
                    Color cell = Color.rgb((best >> 16) & 255, (best >> 8) & 255, best & 255);
                    double cr = contrast(cell, ThemeColors.resolve(p, ColorRole.SURFACE));
                    assertTrue(cr >= MIN_CONTRAST, "zero-cell contrast " + cr + " (dark=" + dark + ")");
                }
            } catch (Throwable x) {
                err[0] = x;
            } finally {
                l.countDown();
            }
        });
        assertTrue(l.await(30, TimeUnit.SECONDS));
        if (err[0] != null) {
            throw err[0];
        }
    }
}
