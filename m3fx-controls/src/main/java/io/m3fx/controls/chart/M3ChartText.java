package io.m3fx.controls.chart;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.function.BiFunction;

/**
 * Hook that lets the embedding application translate the accessible descriptions the charts derive
 * from their data. The translator receives a message key (for example {@code chart.a11y.gauge})
 * and preformatted string arguments, and returns the localized sentence, or {@code null} to fall
 * back to the built-in English text. Without a translator everything stays English.
 */
public final class M3ChartText {

    private static volatile BiFunction<String, Object[], String> translator;

    private static volatile Locale locale = Locale.ENGLISH;

    private M3ChartText() {
    }

    /** Locale used for month and weekday names drawn by the charts (default English). */
    public static void setLocale(Locale value) {
        locale = value == null ? Locale.ENGLISH : value;
    }

    /** The locale charts use for month and weekday names. */
    public static Locale locale() {
        return locale;
    }

    /**
     * Localized caption for {@code key}; {@code fallback} (a MessageFormat pattern) when no
     * translator is installed or it has no entry. Arguments must be preformatted strings.
     */
    public static String text(String key, String fallback, Object... args) {
        BiFunction<String, Object[], String> t = translator;
        if (t != null) {
            String translated = t.apply(key, args);
            if (translated != null) {
                return translated;
            }
        }
        return args.length == 0 ? fallback : MessageFormat.format(fallback, args);
    }

    /** Installs (or, with null, removes) the translator. Existing charts refresh on their next data change. */
    public static void setTranslator(BiFunction<String, Object[], String> value) {
        translator = value;
    }

    static BiFunction<String, Object[], String> translator() {
        return translator;
    }
}
