package io.m3fx.controls.common;

import java.util.function.BiFunction;

public final class M3ControlText {

    private static volatile BiFunction<String, Object[], String> translator;

    private M3ControlText() {
    }

    public static String text(String key, String fallback, Object... args) {
        BiFunction<String, Object[], String> t = translator;
        if (t != null) {
            String translated = t.apply(key, args);
            if (translated != null) {
                return translated;
            }
        }
        return M3Messages.text(key, fallback, args);
    }

    public static void setTranslator(BiFunction<String, Object[], String> value) {
        translator = value;
    }

    static BiFunction<String, Object[], String> translator() {
        return translator;
    }
}
