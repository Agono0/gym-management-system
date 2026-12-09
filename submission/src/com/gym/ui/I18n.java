package com.gym.ui;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.NodeOrientation;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.Locale;
import java.util.PropertyResourceBundle;
import java.util.ResourceBundle;

public final class I18n {

    private static final String BUNDLE_BASE = "com/gym/i18n/messages";
    private static final ObjectProperty<Locale> locale =
            new SimpleObjectProperty<>(initialLocale());
    private static ResourceBundle bundle = loadBundle(locale.get());

    private static final ResourceBundle englishBundle = loadBundle(Locale.ENGLISH);

    private I18n() {
    }

    private static Locale initialLocale() {
        String lang = System.getProperty("gym.lang", "en").toLowerCase(Locale.ROOT);
        return "ar".equals(lang) ? Locale.forLanguageTag("ar") : Locale.ENGLISH;
    }

    private static ResourceBundle loadBundle(Locale value) {
        String suffix = value.getLanguage().equals("ar") ? "_ar" : "";
        String resource = BUNDLE_BASE + suffix + ".properties";
        try (InputStream stream = I18n.class.getClassLoader().getResourceAsStream(resource)) {
            if (stream != null) {
                return new PropertyResourceBundle(stream);
            }
        } catch (IOException ioProblem) {
            System.err.println("[i18n] could not read " + resource + ": " + ioProblem);
        }
        try (InputStream stream = I18n.class.getClassLoader()
                .getResourceAsStream(BUNDLE_BASE + ".properties")) {
            if (stream != null) {
                return new PropertyResourceBundle(stream);
            }
        } catch (IOException ioProblem) {
            System.err.println("[i18n] could not read the base bundle: " + ioProblem);
        }
        return new ListResourceBundleEmpty();
    }

    private static final class ListResourceBundleEmpty extends java.util.ListResourceBundle {
        @Override
        protected Object[][] getContents() {
            return new Object[0][];
        }
    }

    public static ObjectProperty<Locale> localeProperty() {
        return locale;
    }

    public static Locale locale() {
        return locale.get();
    }

    public static void setLocale(Locale value) {
        if (value == null || value.getLanguage().equals(locale.get().getLanguage())) {
            return;
        }
        locale.set(value);
        bundle = loadBundle(value);
        Locale.setDefault(Locale.Category.DISPLAY, value);
        pushLibraryDefaults();
    }

    public static String fontFamily() {
        return isRtl()
                ? io.m3fx.controls.internal.M3Fonts.ARABIC_REGULAR
                : io.m3fx.controls.internal.M3Fonts.LATIN_REGULAR;
    }

    public static void applyFontFamily(javafx.scene.Parent root) {
        if (root == null) {
            return;
        }
        String existing = root.getStyle() == null ? "" : root.getStyle();
        String cleaned = existing.replaceAll("-fx-font-family:\\s*\"[^\"]*\";", "").trim();
        String font = "-fx-font-family: \"" + fontFamily() + "\";";
        root.setStyle(cleaned.isEmpty() ? font : cleaned + " " + font);
        var classes = root.getStyleClass();
        String rtl = io.m3fx.controls.internal.M3Fonts.RTL_STYLE_CLASS;
        if (isRtl()) {
            if (!classes.contains(rtl)) {
                classes.add(rtl);
            }
        } else {
            classes.remove(rtl);
        }
        io.m3fx.controls.icon.M3Icon.refreshAll(root);
    }

    private static void pushLibraryDefaults() {
        io.m3fx.controls.data.M3DataTable.setSearchPromptDefault(tr("table.search.prompt"));
        io.m3fx.controls.data.M3DataTable.setSummaryFormatDefault(tr("table.summary.format"));
        io.m3fx.controls.data.M3DataTable.setEmptyDefaults(tr("table.empty"), tr("table.noMatch"));
        io.m3fx.controls.workout.M3WorkoutText.setTranslator((key, args) -> {
            String pattern = tr(key);
            return pattern.equals(key) ? null : MessageFormat.format(pattern, args);
        });
        io.m3fx.controls.common.M3ControlText.setTranslator((key, args) -> {
            String pattern = tr(key);
            return pattern.equals(key) ? null : MessageFormat.format(pattern, args);
        });
        io.m3fx.controls.common.M3Messages.setLocale(locale.get());
        io.m3fx.controls.chart.M3ChartText.setLocale(locale.get());
        io.m3fx.controls.chart.M3ChartText.setTranslator((key, args) -> {
            String pattern = tr(key);
            return pattern.equals(key) ? null : MessageFormat.format(pattern, args);
        });
    }

    static {
        pushLibraryDefaults();
    }

    public static String isolate(String latin) {
        return latin == null ? null : "\u200E" + latin + "\u200E";
    }

    public static String tr(String key) {
        try {
            return bundle.getString(key);
        } catch (java.util.MissingResourceException missing) {
            return key;
        }
    }

    public static String tr(String key, Object... args) {
        return MessageFormat.format(tr(key), args);
    }

    public static String countCopy(String oneKey, String fewKey, String manyKey, int count,
            Object... args) {
        String key = count == 1 ? oneKey : count >= 3 && count <= 10 ? fewKey : manyKey;
        return args.length == 0 ? tr(key, count) : tr(key, args);
    }

    public static String trEnglish(String key) {
        try {
            return englishBundle.getString(key);
        } catch (java.util.MissingResourceException missing) {
            return key;
        }
    }

    public static boolean isRtl() {
        return locale.get().getLanguage().equals("ar");
    }

    public static NodeOrientation nodeOrientation() {
        return isRtl() ? NodeOrientation.RIGHT_TO_LEFT : NodeOrientation.LEFT_TO_RIGHT;
    }

    public static String bloodTypeForDisplay(String bloodType) {
        String bt = bloodType == null || bloodType.isBlank() ? "-" : bloodType;
        if (!locale.get().getLanguage().equals("ar")) {
            return bt;
        }
        if (bt.endsWith("+")) {
            return bt.substring(0, bt.length() - 1) + " موجب";
        }
        if (bt.endsWith("-")) {
            return bt.substring(0, bt.length() - 1) + " سالب";
        }
        return bt;
    }
}
