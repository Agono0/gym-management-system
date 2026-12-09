package com.gym.ui;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import javafx.scene.paint.Color;

/**
 * The colour half of the theme: one seed colour, plus the name the picker shows for it.
 *
 * <p>A theme is two choices, and this is the second one. {@link AppTheme} is the base mode (light
 * or dark), the way a palette is read; a palette is what the palette is read from. The library
 * derives every colour role from the seed ({@link io.m3fx.core.theme.M3Theme#fromSeed}), so a
 * preset here is not a tinted accent: it is the input the whole tonal palette comes out of, and
 * two presets differ in their surfaces, containers and outlines as well as in their primary.
 *
 * <p>{@link #presets()} is the quick-theme catalogue the Settings screen lists. {@link #custom}
 * is the seed the user picked himself; its seed is stored beside its id so a relaunch comes back
 * to the same colour. Nothing here paints: {@link ThemeManager} resolves and applies.
 */
public final class ThemePalette {

    /** The id of the seed the user picked himself; the seed is stored with it. */
    public static final String CUSTOM_ID = "custom";

    /**
     * The quick themes, in the order Settings lists them. Each seed is a real Material 3 seed
     * colour of its own hue, so picking one changes the surfaces and containers, not just the
     * accent.
     */
    private static final List<ThemePalette> PRESETS = List.of(
            new ThemePalette("purple", "settings.palette.purple", Color.web("#6750A4")),
            new ThemePalette("indigo", "settings.palette.indigo", Color.web("#4355B9")),
            new ThemePalette("blue", "settings.palette.blue", Color.web("#0061A4")),
            new ThemePalette("cyan", "settings.palette.cyan", Color.web("#006874")),
            new ThemePalette("teal", "settings.palette.teal", Color.web("#006A6A")),
            new ThemePalette("green", "settings.palette.green", Color.web("#386A20")),
            new ThemePalette("lime", "settings.palette.lime", Color.web("#4C662B")),
            new ThemePalette("amber", "settings.palette.amber", Color.web("#8B5000")),
            new ThemePalette("orange", "settings.palette.orange", Color.web("#9A4600")),
            new ThemePalette("red", "settings.palette.red", Color.web("#B3261E")),
            new ThemePalette("pink", "settings.palette.pink", Color.web("#984061")),
            new ThemePalette("brown", "settings.palette.brown", Color.web("#6F5B40")));

    /** The palette a fresh install starts on, and the fallback when a stored one is unusable. */
    public static final ThemePalette DEFAULT = PRESETS.get(0);

    private final String id;
    private final String nameKey;
    private final Color seed;

    private ThemePalette(String id, String nameKey, Color seed) {
        this.id = id;
        this.nameKey = nameKey;
        this.seed = seed;
    }

    /** The quick themes, in the order Settings lists them. */
    public static List<ThemePalette> presets() {
        return PRESETS;
    }

    /**
     * The seed the user picked himself.
     *
     * @param seed the seed colour; {@code null} falls back to {@link #DEFAULT}
     */
    public static ThemePalette custom(Color seed) {
        return new ThemePalette(CUSTOM_ID, "settings.palette.custom",
                seed == null ? DEFAULT.seed : seed);
    }

    /**
     * Looks a quick theme up by its stored id. An unknown or blank id is empty rather than an
     * exception: a preferences file written by another build must never stop the app opening.
     */
    public static Optional<ThemePalette> byId(String id) {
        if (id == null) {
            return Optional.empty();
        }
        String wanted = id.trim().toLowerCase(Locale.ROOT);
        for (ThemePalette palette : PRESETS) {
            if (palette.id.equals(wanted)) {
                return Optional.of(palette);
            }
        }
        return Optional.empty();
    }

    /**
     * The palette a stored pair names: a quick theme by id, the custom seed by its stored hex,
     * and {@link #DEFAULT} when neither is usable.
     *
     * @param id the stored palette id
     * @param seedHex the stored custom seed, as {@code #rrggbb}
     */
    public static ThemePalette fromStored(String id, String seedHex) {
        if (id != null && CUSTOM_ID.equalsIgnoreCase(id.trim())) {
            Color stored = parse(seedHex);
            return custom(stored == null ? DEFAULT.seed : stored);
        }
        return byId(id).orElse(DEFAULT);
    }

    /** The stable identifier written to the preferences file (never the label, which translates). */
    public String id() {
        return id;
    }

    /** Bundle key of the palette's name, resolved through {@link I18n} at render time. */
    public String nameKey() {
        return nameKey;
    }

    /** The seed colour every role of this palette is derived from. */
    public Color seed() {
        return seed;
    }

    /** Whether this palette is the user's own seed rather than a quick theme. */
    public boolean isCustom() {
        return CUSTOM_ID.equals(id);
    }

    /** The palette's name in the active language. */
    public String displayName() {
        return I18n.tr(nameKey);
    }

    /** The seed as {@code #rrggbb}, the form the preferences file stores. */
    public String seedHex() {
        return hex(seed);
    }

    /** A colour as {@code #rrggbb}: the stored form, and what the picker shows beside its seed. */
    public static String hex(Color color) {
        Color value = color == null ? DEFAULT.seed : color;
        return String.format(Locale.ROOT, "#%02x%02x%02x",
                Math.round(value.getRed() * 255),
                Math.round(value.getGreen() * 255),
                Math.round(value.getBlue() * 255));
    }

    @Override
    public String toString() {
        return id + " " + seedHex();
    }

    /** A stored {@code #rrggbb}, or null when it is missing or not a colour. */
    private static Color parse(String hex) {
        if (hex == null || hex.isBlank()) {
            return null;
        }
        try {
            return Color.web(hex.trim());
        } catch (IllegalArgumentException notAColour) {
            return null;
        }
    }
}
