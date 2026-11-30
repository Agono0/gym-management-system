package io.m3fx.controls.common;

import java.text.MessageFormat;
import java.util.function.BiFunction;

/**
 * Hook that lets the embedding application translate the accessible copy the non-chart controls
 * derive themselves (stepper state announcements and the like). Same contract as the chart and
 * workout hooks: the translator receives a message key and preformatted string arguments and
 * returns the localized sentence, or {@code null} to fall back to the built-in English text.
 * Without a translator everything stays English.
 */
public final class M3ControlText {

    private static volatile BiFunction<String, Object[], String> translator;

    private M3ControlText() {
    }

    /**
     * Localized copy for {@code key}; {@code fallback} (a MessageFormat pattern) when no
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

    /** Installs (or, with null, removes) the translator. */
    public static void setTranslator(BiFunction<String, Object[], String> value) {
        translator = value;
    }

    static BiFunction<String, Object[], String> translator() {
        return translator;
    }
}
