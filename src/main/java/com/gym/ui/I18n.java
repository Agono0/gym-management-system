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

/**
 * App-wide text localization: every user-visible string on the 19 screens reads through
 * {@link #tr(String)} from the bundle family {@code com/gym/i18n/messages[_ar].properties}
 * (UTF-8). The locale is a live property — switching it reloads the bundle and fires the
 * listeners the shell uses to re-render the current screen and flip the scene orientation.
 *
 * <p>Defaults: English ({@code messages.properties}); Arabic ({@code messages_ar.properties})
 * enables {@link #isRtl()} and {@link #nodeOrientation()}. A missing key falls back to the key
 * itself (never a crash) and is reported once on stderr so translations can be audited.
 *
 * <p>Initial language: the {@code gym.lang} system property ({@code en}/{@code ar}), English
 * when absent or unrecognized.
 */
public final class I18n {

    private static final String BUNDLE_BASE = "com/gym/i18n/messages";
    private static final ObjectProperty<Locale> locale =
            new SimpleObjectProperty<>(initialLocale());
    private static ResourceBundle bundle = loadBundle(locale.get());

    /**
     * The English bundle, loaded once and never switched. Values that are stored data rather than
     * copy (the specialization names the roster keys on) have to read the same in every session,
     * so they read here instead of through {@link #tr(String)}.
     */
    private static final ResourceBundle englishBundle = loadBundle(Locale.ENGLISH);

    private I18n() {
    }

    /** Resolves the startup language from {@code gym.lang} (default English). */
    private static Locale initialLocale() {
        String lang = System.getProperty("gym.lang", "en").toLowerCase(Locale.ROOT);
        return "ar".equals(lang) ? Locale.forLanguageTag("ar") : Locale.ENGLISH;
    }

    /** Reads a bundle fully as UTF-8 (ResourceBundle's default reader is ISO-8859-1 pre-Java 9
     *  only for .property syntax; an explicit UTF-8 stream keeps Arabic exact on every JVM). */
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
        // Missing Arabic bundle (or read failure): English copy, keys still resolve.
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

    /** Last-resort empty bundle: {@link #tr} falls back to the key itself. */
    private static final class ListResourceBundleEmpty extends java.util.ListResourceBundle {
        @Override
        protected Object[][] getContents() {
            return new Object[0][];
        }
    }

    /** The live locale; listeners re-render the UI when it changes. */
    public static ObjectProperty<Locale> localeProperty() {
        return locale;
    }

    /** Current locale. */
    public static Locale locale() {
        return locale.get();
    }

    /** Switches language (e.g. {@code Locale.ENGLISH} / {@code Locale.forLanguageTag("ar")}). */
    public static void setLocale(Locale value) {
        if (value == null || value.getLanguage().equals(locale.get().getLanguage())) {
            return;
        }
        locale.set(value);
        bundle = loadBundle(value);
        // Library components (M3Calendar month names, date displays) read the default
        // DISPLAY locale, so it must follow the app language for Arabic to appear.
        Locale.setDefault(Locale.Category.DISPLAY, value);
        pushLibraryDefaults();
    }

    /**
     * Font family for the active language: the bundled Arabic face for RTL, the Regular Latin face
     * otherwise. It is the Regular face and not the "Roboto" family on purpose: the family
     * resolves every weight below bold to its Medium face, so naming the family would render all
     * inherited text at 500. The stylesheet names a face per role on top of this.
     */
    public static String fontFamily() {
        return isRtl()
                ? io.m3fx.controls.internal.M3Fonts.ARABIC_REGULAR
                : io.m3fx.controls.internal.M3Fonts.LATIN_REGULAR;
    }

    /**
     * Applies {@link #fontFamily()} to a scene root. JavaFX font properties are inherited, so the
     * whole tree switches face; call it once the scene exists and again on every language toggle.
     *
     * <p>Arabic used to be drawn by whatever Arabic face the machine had, because Roboto has no
     * Arabic glyphs. That fallback's advance widths differ from the measured width, which pushed
     * Arabic labels over their neighbours (a section heading under its filter field, carousel
     * labels past the card edge).
     */
    public static void applyFontFamily(javafx.scene.Parent root) {
        if (root == null) {
            return;
        }
        String existing = root.getStyle() == null ? "" : root.getStyle();
        String cleaned = existing.replaceAll("-fx-font-family:\\s*\"[^\"]*\";", "").trim();
        String font = "-fx-font-family: \"" + fontFamily() + "\";";
        root.setStyle(cleaned.isEmpty() ? font : cleaned + " " + font);
        // The type scale names its faces, and every Latin face has an Arabic counterpart in
        // the stylesheet's .root.rtl block (m3fx.css). The class is what turns those on, so it
        // has to move with the language, not just the inherited family above.
        var classes = root.getStyleClass();
        String rtl = io.m3fx.controls.internal.M3Fonts.RTL_STYLE_CLASS;
        if (isRtl()) {
            if (!classes.contains(rtl)) {
                classes.add(rtl);
            }
        } else {
            classes.remove(rtl);
        }
        // Direction-bearing icons read the same marker, and a style class on an ancestor does not
        // reach an icon's own listeners, so the icons are refreshed with the language here.
        io.m3fx.controls.icon.M3Icon.refreshAll(root);
    }

    /** Pushes the table library's locale-aware defaults (search prompt, pagination summary). */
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
        // The library's own copy (status words, empty states, accessible names) resolves in the
        // app language too, so a key the app bundle does not carry still comes out Arabic.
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

    /** Translates a key, falling back to the key itself when a translation is missing. */
    /**
     * Wraps a Latin run (an id, a code, a number) in left-to-right marks: U+200E LEFT-TO-RIGHT
     * MARK on both sides. Without them an id placed next to Arabic text reorders with the
     * surrounding words, so "M-0002" and the name it belongs to swap places and the name's own
     * words come out in the wrong order. Harmless in left-to-right text, where the marks are
     * invisible.
     *
     * <p>These are marks rather than U+2068 FIRST STRONG ISOLATE ... U+2069 POP DIRECTIONAL
     * ISOLATE because no font bundled with the app carries the isolate pair: the Arabic face
     * and Roboto both lack U+2068 and U+2069, so every isolated string rendered a missing-glyph
     * box in both languages. Both faces do carry U+200E. The marks pin the run's direction and
     * its two edges, which is what these call sites need (an id or a date sitting between
     * Arabic words); a full isolate would additionally stop the run's direction from reaching
     * the paragraph, and that is the one property this gives up to stay renderable.
     */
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

    /** Translates and formats with {@link MessageFormat} arguments. */
    public static String tr(String key, Object... args) {
        return MessageFormat.format(tr(key), args);
    }

    /**
     * Translates a key against the English bundle, whatever the live locale is, for values the app
     * stores and compares rather than shows. A missing key falls back to the key itself, the same
     * way {@link #tr(String)} does.
     */
    public static String countCopy(String oneKey, String fewKey, String manyKey, int count) {
        if (count == 1) {
            return tr(oneKey, count);
        }
        if (count >= 3 && count <= 10) {
            return tr(fewKey, count);
        }
        return tr(manyKey, count);
    }

    public static String trEnglish(String key) {
        try {
            return englishBundle.getString(key);
        } catch (java.util.MissingResourceException missing) {
            return key;
        }
    }

    /** True when the active locale reads right-to-left (Arabic). */
    public static boolean isRtl() {
        return locale.get().getLanguage().equals("ar");
    }

    /** The JavaFX orientation matching the active locale. */
    public static NodeOrientation nodeOrientation() {
        return isRtl() ? NodeOrientation.RIGHT_TO_LEFT : NodeOrientation.LEFT_TO_RIGHT;
    }

    /**
     * Blood group for display: in Arabic the trailing "+" / "-" is a neutral glyph that the
     * bidi algorithm detaches from the letter ("O+" renders as "+O" at a line end, or jumps
     * onto the next Latin token), so the sign is spelled out ("O موجب" / "O سالب"), matching
     * how a receptionist reads it aloud. Other locales keep the value unchanged.
     */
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
