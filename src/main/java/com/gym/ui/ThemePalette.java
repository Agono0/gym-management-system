package com.gym.ui;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import javafx.scene.paint.Color;

public final class ThemePalette {

    public static final String CUSTOM_ID = "custom";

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

    public static final ThemePalette DEFAULT = PRESETS.get(0);

    private final String id;
    private final String nameKey;
    private final Color seed;

    private ThemePalette(String id, String nameKey, Color seed) {
        this.id = id;
        this.nameKey = nameKey;
        this.seed = seed;
    }

    public static List<ThemePalette> presets() {
        return PRESETS;
    }

    public static ThemePalette custom(Color seed) {
        return new ThemePalette(CUSTOM_ID, "settings.palette.custom",
                seed == null ? DEFAULT.seed : seed);
    }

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

    public static ThemePalette fromStored(String id, String seedHex) {
        if (id != null && CUSTOM_ID.equalsIgnoreCase(id.trim())) {
            Color stored = parse(seedHex);
            return custom(stored == null ? DEFAULT.seed : stored);
        }
        return byId(id).orElse(DEFAULT);
    }

    public String id() {
        return id;
    }

    public String nameKey() {
        return nameKey;
    }

    public Color seed() {
        return seed;
    }

    public boolean isCustom() {
        return CUSTOM_ID.equals(id);
    }

    public String displayName() {
        return I18n.tr(nameKey);
    }

    public String seedHex() {
        return hex(seed);
    }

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
