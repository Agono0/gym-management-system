package com.gym.ui;

import io.m3fx.core.theme.M3Theme;
import io.m3fx.core.theme.ThemeVariant;
import java.util.Locale;
import java.util.Optional;
import javafx.scene.paint.Color;

/**
 * The themes the app ships, each one a set of token values rather than a stylesheet.
 *
 * <p>A theme here is the four inputs the library resolves the whole palette from — seed,
 * variant, dark and contrast ({@link M3Theme#fromSeed(Color, ThemeVariant, boolean, double)}) —
 * so every colour role, the surface ramp and the state layers are generated rather than
 * redefined. No theme carries a rule for a component, and none can leave one unstyled: every
 * theme defines every role the stylesheets look up, which is what {@code AppThemeTest} holds.
 *
 * <p>{@link #LIGHT} is {@link #DEFAULT}: a fresh install opens in the light theme, and the pick
 * made in Settings overrides it and is stored by {@link ThemePreferences}. The declaration
 * order is the order Settings lists the themes in.
 */
public enum AppTheme {

    /** Light surfaces: what a fresh install starts on. */
    LIGHT("light", "settings.theme.light.name", "settings.theme.light.detail",
            false, M3Theme.CONTRAST_STANDARD),

    /** Dark surfaces: the same brand palette resolved against a dark background. */
    DARK("dark", "settings.theme.dark.name", "settings.theme.dark.detail",
            true, M3Theme.CONTRAST_STANDARD);

    /** The scheme family: one palette, two readings of it. */
    private static final ThemeVariant VARIANT = ThemeVariant.TONAL_SPOT;

    /** The theme a fresh install starts on, and the fallback when a stored choice is unusable. */
    public static final AppTheme DEFAULT = LIGHT;

    private final String id;
    private final String nameKey;
    private final String detailKey;
    private final boolean dark;
    private final double contrast;

    AppTheme(String id, String nameKey, String detailKey, boolean dark, double contrast) {
        this.id = id;
        this.nameKey = nameKey;
        this.detailKey = detailKey;
        this.dark = dark;
        this.contrast = contrast;
    }

    /**
     * The stable identifier written to the preferences file. It is never the label: a label
     * changes with the language, a stored value must not.
     */
    public String id() {
        return id;
    }

    /** Bundle key of the theme's name, resolved through {@link I18n} at render time. */
    public String nameKey() {
        return nameKey;
    }

    /** Bundle key of the one line that says what the theme is for. */
    public String detailKey() {
        return detailKey;
    }

    /** Whether the theme resolves against a dark background. */
    public boolean dark() {
        return dark;
    }

    /** The M3 contrast level the theme resolves with. */
    public double contrast() {
        return contrast;
    }

    /** The theme's name in the active language. */
    public String displayName() {
        return I18n.tr(nameKey);
    }

    /** The theme's one-line description in the active language. */
    public String detail() {
        return I18n.tr(detailKey);
    }

    /**
     * Resolves this theme's token values from the palette in force.
     *
     * <p>The mode is this enum; the colour is the {@link ThemePalette} the user picked, held by
     * {@link ThemeManager} so there is one answer to "which palette" for every screen. That is
     * why a palette change needs no per-screen patch: every screen already asks this method.
     */
    public M3Theme resolve() {
        return resolveWith(ThemeManager.palette().seed());
    }

    /**
     * Resolves this mode's token values from an arbitrary seed. The theme picker's preview uses
     * it so a swatch shows the roles the library would derive, from the same variant, mode and
     * contrast as the theme in force - not a tinted accent.
     *
     * @param seed the seed colour to derive from
     */
    public M3Theme resolveWith(Color seed) {
        return M3Theme.fromSeed(seed == null ? ThemePalette.DEFAULT.seed() : seed,
                VARIANT, dark, contrast);
    }

    /**
     * Looks a theme up by its stored {@link #id()}. An unknown or blank id is empty rather than
     * an exception: a preferences file written by another build must never stop the app from
     * opening, and the caller falls back to {@link #DEFAULT}.
     */
    public static Optional<AppTheme> byId(String id) {
        if (id == null) {
            return Optional.empty();
        }
        String wanted = id.trim().toLowerCase(Locale.ROOT);
        for (AppTheme theme : values()) {
            if (theme.id.equals(wanted)) {
                return Optional.of(theme);
            }
        }
        return Optional.empty();
    }
}
