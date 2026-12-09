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

public final class M3Messages {

    private static final String PATH = "/io/m3fx/i18n/messages";

    private static final Map<String, Properties> CACHE = new HashMap<>();

    private static volatile Locale locale;

    private M3Messages() {
    }

    public static void setLocale(Locale value) {
        locale = value;
    }

    public static Locale locale() {
        Locale pinned = locale;
        return pinned == null ? Locale.getDefault() : pinned;
    }

    public static String text(String key, String englishFallback, Object... args) {
        Locale active = locale();
        String pattern = lookup(key, active);
        if (pattern == null) {
            pattern = englishFallback;
        }
        return args.length == 0 ? pattern : new MessageFormat(pattern, active).format(args);
    }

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
                properties.clear();
            }
            CACHE.put(tag, properties);
            return properties;
        }
    }
}
