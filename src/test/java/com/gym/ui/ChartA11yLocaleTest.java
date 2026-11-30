package com.gym.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.controls.chart.M3GaugeChart;
import io.m3fx.controls.chart.M3Sparkline;
import java.util.Locale;
import java.util.ResourceBundle;
import javafx.application.Platform;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Chart accessible text follows the app language and every chart key exists in both bundles. */
class ChartA11yLocaleTest {

    @BeforeAll
    static void fx() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException ignored) {
            // already running
        }
    }

    @AfterEach
    void restore() {
        I18n.setLocale(Locale.ENGLISH);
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
    void englishAndArabicDescriptions() throws Exception {
        I18n.setLocale(Locale.ENGLISH);
        assertEquals("Trend, 3 points, from 1 to 3, low 1, high 3",
                onFx(() -> new M3Sparkline(1, 2, 3).getAccessibleText()));
        I18n.setLocale(Locale.forLanguageTag("ar"));
        String ar = onFx(() -> new M3Sparkline(1, 2, 3).getAccessibleText());
        assertEquals("الاتجاه، 3 نقطة، من 1 إلى 3، الأدنى 1، الأعلى 3", ar);
        String gauge = onFx(() -> {
            M3GaugeChart g = new M3GaugeChart("Heart", 0, 200, "bpm");
            g.setValue(120);
            return g.getAccessibleText();
        });
        assertEquals("Heart: 120 bpm، النطاق من 0 إلى 200", gauge);
    }

    @Test
    void everyChartKeyExistsInBothBundlesAndDiffers() {
        ResourceBundle en = ResourceBundle.getBundle("com.gym.i18n.messages", Locale.ENGLISH);
        ResourceBundle ar = ResourceBundle.getBundle("com.gym.i18n.messages", Locale.forLanguageTag("ar"));
        int n = 0;
        for (String k : java.util.Collections.list(en.getKeys())) {
            if (k.startsWith("chart.a11y.")) {
                n++;
                assertTrue(ar.containsKey(k), "missing ar " + k);
                assertFalse(ar.getString(k).equals(en.getString(k)) && !k.contains("stage"),
                        "untranslated " + k);
            }
        }
        assertTrue(n >= 26, "expected chart keys, found " + n);
    }
}
