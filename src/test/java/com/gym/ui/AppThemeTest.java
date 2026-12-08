package com.gym.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.core.theme.ColorRole;
import io.m3fx.core.theme.M3Theme;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * The theme catalogue's contract: every theme defines every token the app's stylesheets look up,
 * every theme keeps its text readable, and the two themes are genuinely two.
 *
 * <p>The completeness check is the one that matters most. A theme is only token values, so the
 * failure mode is not a second stylesheet that disagrees with the first: it is a role that one
 * theme never defines, which leaves every component naming that role unstyled and silently
 * transparent. The token list is read from the stylesheets themselves, not from a copy, so a
 * component that starts using a new role is covered the moment it is written.
 */
class AppThemeTest {

    /** A looked-up colour token as the stylesheets spell it. */
    private static final Pattern COLOUR_TOKEN = Pattern.compile("-md-sys-color-[a-z0-9-]+");

    /** The stylesheets that paint the app and its components. */
    private static final List<String> STYLESHEETS =
            List.of("/theme/app.css", "/io/m3fx/css/m3fx.css", "/io/m3fx/css/glass.css");

    @ParameterizedTest
    @EnumSource(AppTheme.class)
    void definesEveryColourRole(AppTheme theme) {
        String css = theme.resolve().toCss();
        for (ColorRole role : ColorRole.values()) {
            assertTrue(css.contains("  " + role.cssVariable() + ": "),
                    theme.id() + " defines no " + role.cssVariable()
                            + ", so every component that names it would paint nothing");
        }
    }

    @ParameterizedTest
    @EnumSource(AppTheme.class)
    void definesEveryTokenTheStylesheetsLookUp(AppTheme theme) {
        String css = theme.resolve().toCss();
        Set<String> tokens = tokensTheStylesheetsName();
        assertFalse(tokens.isEmpty(), "no colour tokens found in " + STYLESHEETS);
        for (String token : tokens) {
            assertTrue(css.contains("  " + token + ": "),
                    theme.id() + " leaves " + token + " undefined, so the rule that names it is dead");
        }
    }

    @ParameterizedTest
    @EnumSource(AppTheme.class)
    void keepsTextReadableAgainstItsSurface(AppTheme theme) {
        M3Theme resolved = theme.resolve();
        assertContrast(4.5, resolved, ColorRole.ON_SURFACE, ColorRole.SURFACE, theme);
        assertContrast(4.5, resolved, ColorRole.ON_SURFACE_VARIANT, ColorRole.SURFACE, theme);
        assertContrast(4.5, resolved, ColorRole.ON_PRIMARY, ColorRole.PRIMARY, theme);
        assertContrast(4.5, resolved, ColorRole.ON_SECONDARY_CONTAINER,
                ColorRole.SECONDARY_CONTAINER, theme);
        assertContrast(3.0, resolved, ColorRole.OUTLINE, ColorRole.SURFACE, theme);
    }

    @Test
    void lightAndDarkResolveDifferentSurfaces() {
        Color light = AppTheme.LIGHT.resolve().get(ColorRole.SURFACE);
        Color dark = AppTheme.DARK.resolve().get(ColorRole.SURFACE);
        assertTrue(relativeLuminance(light) > 0.5,
                "the light theme's surface must be a light colour, was " + light);
        assertTrue(relativeLuminance(dark) < 0.2,
                "the dark theme's surface must be a dark colour, was " + dark);
    }

    @Test
    void aFreshInstallStartsOnTheLightTheme() {
        assertEquals(AppTheme.LIGHT, AppTheme.DEFAULT);
        assertFalse(AppTheme.DEFAULT.dark());
    }

    @Test
    void everyThemeRoundTripsThroughItsStoredId() {
        for (AppTheme theme : AppTheme.values()) {
            assertEquals(theme, AppTheme.byId(theme.id()).orElseThrow());
            assertEquals(theme, AppTheme.byId("  " + theme.id().toUpperCase(Locale.ROOT) + " ").orElseThrow());
        }
        assertTrue(AppTheme.byId(null).isEmpty());
        assertTrue(AppTheme.byId("").isEmpty());
        assertTrue(AppTheme.byId("no-such-theme").isEmpty());
    }

    @Test
    void everyThemeNamesItselfInBothLanguages() {
        Locale original = I18n.locale();
        try {
            for (AppTheme theme : AppTheme.values()) {
                I18n.setLocale(Locale.ENGLISH);
                assertFalse(theme.displayName().equals(theme.nameKey()),
                        theme.nameKey() + " has no English value");
                assertFalse(theme.detail().equals(theme.detailKey()),
                        theme.detailKey() + " has no English value");
                I18n.setLocale(Locale.forLanguageTag("ar"));
                assertFalse(theme.displayName().equals(theme.nameKey()),
                        theme.nameKey() + " has no Arabic value");
                assertFalse(theme.detail().equals(theme.detailKey()),
                        theme.detailKey() + " has no Arabic value");
            }
        } finally {
            I18n.setLocale(original);
        }
    }

    /** Asserts one role reaches {@code minimum} WCAG contrast against another. */
    private static void assertContrast(double minimum, M3Theme theme, ColorRole text,
            ColorRole background, AppTheme label) {
        double ratio = contrastRatio(theme.get(text), theme.get(background));
        assertTrue(ratio >= minimum, label.id() + " puts " + text + " on " + background
                + " at " + String.format(Locale.ROOT, "%.2f", ratio) + ":1, under "
                + minimum + ":1");
    }

    /** WCAG relative-contrast ratio of two opaque colours. */
    static double contrastRatio(Color first, Color second) {
        double a = relativeLuminance(first);
        double b = relativeLuminance(second);
        double lighter = Math.max(a, b);
        double darker = Math.min(a, b);
        return (lighter + 0.05) / (darker + 0.05);
    }

    /** WCAG relative luminance of an sRGB colour. */
    static double relativeLuminance(Color color) {
        return 0.2126 * linear(color.getRed())
                + 0.7152 * linear(color.getGreen())
                + 0.0722 * linear(color.getBlue());
    }

    /** One sRGB channel, linearised for luminance. */
    private static double linear(double channel) {
        return channel <= 0.04045 ? channel / 12.92 : Math.pow((channel + 0.055) / 1.055, 2.4);
    }

    /** Every {@code -md-sys-color-*} name the shipped stylesheets reference. */
    private static Set<String> tokensTheStylesheetsName() {
        Set<String> tokens = new LinkedHashSet<>();
        for (String path : STYLESHEETS) {
            String css = read(path);
            Matcher matcher = COLOUR_TOKEN.matcher(css);
            while (matcher.find()) {
                String token = matcher.group();
                // The stylesheets also write the bare prefix in prose ("a -md-sys-color-* name").
                if (!token.equals("-md-sys-color-")) {
                    tokens.add(token);
                }
            }
        }
        return tokens;
    }

    /** Reads one classpath stylesheet. */
    private static String read(String path) {
        try (InputStream stream = AppThemeTest.class.getResourceAsStream(path)) {
            assertNotNull(stream, "missing stylesheet " + path);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException problem) {
            throw new IllegalStateException("cannot read " + path, problem);
        }
    }
}
