package io.m3fx.controls.common;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * The library's own copy, in the language the app is running in.
 *
 * <p>The controls derive text themselves — accessible names, empty states, equipment status words —
 * so a library that only spoke English left every one of those English in an Arabic build. The
 * built-in defaults live in {@code /io/m3fx/i18n/messages.properties} (English) and
 * {@code messages_ar.properties}; an application overrides any of them through the translator
 * hooks on {@link M3ControlText}, {@code M3ChartText} and {@code M3WorkoutText}.
 *
 * <p>Resolution order, per string: the application's translator, then this bundle for the active
 * locale, then the English fallback compiled into the call site.
 *
 * <p>The bundles are read with {@link Class#getResourceAsStream}, not {@code ResourceBundle}: the
 * library is a named module, and a resource bundle in a package it does not export is not visible
 * to {@code ResourceBundle} lookups. A language with no bundle of its own falls back to English.
 *
 * <p>The locale defaults to the JVM's; {@link #setLocale} pins it when the app switches language
 * inside a running JVM, which is what the gym shell does.
 */
public final class M3Messages {

    /** Resource directory of the bundles. */
    private static final String PATH = "/io/m3fx/i18n/messages";

    /** Loaded bundles, keyed by language tag (empty string for the English base). */
    private static final Map<String, Properties> CACHE = new HashMap<>();

    /** Pinned locale, or {@code null} to follow the JVM default. */
    private static volatile Locale locale;

    private M3Messages() {
    }

    /**
     * Pins the locale the library copy is resolved in; {@code null} follows the JVM default again.
     *
     * @param value the locale to use, or {@code null}
     */
    public static void setLocale(Locale value) {
        locale = value;
    }

    /** The locale library copy is resolved in. */
    public static Locale locale() {
        Locale pinned = locale;
        return pinned == null ? Locale.getDefault() : pinned;
    }

    /**
     * Library text for a key in the active locale.
     *
     * @param key message key
     * @param englishFallback the English pattern compiled into the call site
     * @param args arguments for the {@link MessageFormat} pattern
     * @return the localized sentence, or the formatted English fallback when the key is unknown
     */
    public static String text(String key, String englishFallback, Object... args) {
        Locale active = locale();
        String pattern = lookup(key, active);
        if (pattern == null) {
            pattern = englishFallback;
        }
        return args.length == 0 ? pattern : new MessageFormat(pattern, active).format(args);
    }

    /** The raw pattern for a key in a locale, or {@code null} when no bundle carries it. */
    static String lookup(String key, Locale active) {
        String language = active == null ? "" : active.getLanguage();
        if (!language.isEmpty()) {
            String localized = bundle(language).getProperty(key);
            if (localized != null) {
                return localized;
            }
        }
        return bundle("").getProperty(key);
    }

    /** Loads (once) the bundle for a language tag; an absent bundle is an empty one. */
    private static Properties bundle(String language) {
        String tag = language == null ? "" : language;
        synchronized (CACHE) {
            Properties loaded = CACHE.get(tag);
            if (loaded != null) {
                return loaded;
            }
            Properties properties = new Properties();
            String resource = tag.isEmpty() ? PATH + ".properties" : PATH + "_" + tag + ".properties";
            try (InputStream in = M3Messages.class.getResourceAsStream(resource)) {
                if (in != null) {
                    try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                        properties.load(reader);
                    }
                }
            } catch (IOException unreadable) {
                // An unreadable bundle is an empty one: the English fallback at the call site stands.
                properties.clear();
            }
            CACHE.put(tag, properties);
            return properties;
        }
    }
}
