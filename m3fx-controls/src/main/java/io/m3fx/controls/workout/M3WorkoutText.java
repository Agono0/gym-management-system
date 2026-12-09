package io.m3fx.controls.workout;

import java.util.function.BiFunction;

public final class M3WorkoutText {

    private static volatile BiFunction<String, Object[], String> translator;

    private M3WorkoutText() {
    }

    public static void setTranslator(BiFunction<String, Object[], String> value) {
        translator = value;
    }

    static String text(String key, String fallback, Object... args) {
        BiFunction<String, Object[], String> t = translator;
        if (t != null) {
            String translated = t.apply(key, args);
            if (translated != null) {
                return translated;
            }
        }
        return io.m3fx.controls.common.M3Messages.text(key, fallback, args);
    }
}
