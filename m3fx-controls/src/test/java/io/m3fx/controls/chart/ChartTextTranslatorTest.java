package io.m3fx.controls.chart;

import static org.junit.jupiter.api.Assertions.assertEquals;

import javafx.application.Platform;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The translator hook replaces derived descriptions; without it English is unchanged. */
class ChartTextTranslatorTest {

    @BeforeAll
    static void fx() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException ignored) {
            // already running
        }
    }

    @AfterEach
    void reset() {
        M3ChartText.setTranslator(null);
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
    void englishPatternsWorkWithoutTranslator() throws Exception {
        assertEquals("Trend, 3 points, from 1 to 3, low 1, high 3",
                onFx(() -> new M3Sparkline(1, 2, 3).getAccessibleText()));
        assertEquals("Trend, no data", onFx(() -> new M3Sparkline().getAccessibleText()));
    }

    @Test
    void translatorReceivesKeyAndPreformattedArguments() throws Exception {
        java.util.List<String> seen = new java.util.ArrayList<>();
        M3ChartText.setTranslator((key, args) -> {
            seen.add(key + java.util.Arrays.toString(args));
            return key.equals("chart.a11y.trend") ? "T:" + String.join("|", java.util.Arrays.stream(args)
                    .map(String::valueOf).toList()) : null;
        });
        assertEquals("T:3|1|3|1|3", onFx(() -> new M3Sparkline(1, 2, 3).getAccessibleText()));
        // A null answer falls back to English for that key only.
        assertEquals("Trend, no data", onFx(() -> new M3Sparkline().getAccessibleText()));
        assertEquals(true, seen.contains("chart.a11y.trend[3, 1, 3, 1, 3]"));
    }

    @Test
    void apostrophesInEnglishPatternsAreLiteral() {
        assertEquals("it's 5", ChartA11y.t("x", "it's {0}", "5"));
    }
}
