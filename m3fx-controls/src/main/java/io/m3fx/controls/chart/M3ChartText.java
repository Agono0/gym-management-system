package io.m3fx.controls.chart;

import java.util.function.BiFunction;

/**
 * Hook that lets the embedding application translate the accessible descriptions the charts derive
 * from their data. The translator receives a message key (for example {@code chart.a11y.gauge})
 * and preformatted string arguments, and returns the localized sentence, or {@code null} to fall
 * back to the built-in English text. Without a translator everything stays English.
 */
public final class M3ChartText {

    private static volatile BiFunction<String, Object[], String> translator;

    private M3ChartText() {
    }

    /** Installs (or, with null, removes) the translator. Existing charts refresh on their next data change. */
    public static void setTranslator(BiFunction<String, Object[], String> value) {
        translator = value;
    }

    static BiFunction<String, Object[], String> translator() {
        return translator;
    }
}
