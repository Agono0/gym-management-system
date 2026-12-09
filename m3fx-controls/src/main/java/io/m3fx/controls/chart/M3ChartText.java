package io.m3fx.controls.chart;

import java.util.Locale;
import java.util.function.BiFunction;

public final class M3ChartText {

    private static volatile BiFunction<String, Object[], String> translator;

    private static volatile Locale locale = Locale.ENGLISH;

    private M3ChartText() {
    }

    public static void setLocale(Locale value) {
        locale = value == null ? Locale.ENGLISH : value;
    }

    public static Locale locale() {
        return locale;
    }

    public static String text(String key, String fallback, Object... args) {
        BiFunction<String, Object[], String> t = translator;
        if (t != null) {
            String translated = t.apply(key, args);
            if (translated != null) {
                return translated;
            }
        }
        return io.m3fx.controls.common.M3Messages.text(key, fallback, args);
    }

    public static void setTranslator(BiFunction<String, Object[], String> value) {
        translator = value;
    }

    static BiFunction<String, Object[], String> translator() {
        return translator;
    }
}
