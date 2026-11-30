package io.m3fx.controls.workout;

import java.text.MessageFormat;
import java.util.function.BiFunction;

/**
 * Hook that lets the embedding application translate the fixed captions of the workout controls
 * (interval timer, rep counter, heart-rate zones). The translator receives a message key such as
 * {@code workout.timer.pause} and preformatted string arguments and returns the localized text,
 * or {@code null} to keep the built-in English default. Without a translator everything stays
 * English.
 */
public final class M3WorkoutText {

    private static volatile BiFunction<String, Object[], String> translator;

    private M3WorkoutText() {
    }

    /** Installs (or, with null, removes) the translator. */
    public static void setTranslator(BiFunction<String, Object[], String> value) {
        translator = value;
    }

    /** Localized text for {@code key}; {@code fallback} (a MessageFormat pattern) when none. */
    static String text(String key, String fallback, Object... args) {
        BiFunction<String, Object[], String> t = translator;
        if (t != null) {
            String translated = t.apply(key, args);
            if (translated != null) {
                return translated;
            }
        }
        return args.length == 0 ? fallback : MessageFormat.format(fallback, args);
    }
}
