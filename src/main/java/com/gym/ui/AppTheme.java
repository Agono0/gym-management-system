package com.gym.ui;

import io.m3fx.core.theme.M3Theme;
import io.m3fx.core.theme.ThemeVariant;
import java.util.Locale;
import java.util.Optional;
import javafx.scene.paint.Color;

public enum AppTheme {

    LIGHT("light", "settings.theme.light.name", "settings.theme.light.detail",
            false, M3Theme.CONTRAST_STANDARD),

    DARK("dark", "settings.theme.dark.name", "settings.theme.dark.detail",
            true, M3Theme.CONTRAST_STANDARD);

    private static final ThemeVariant VARIANT = ThemeVariant.TONAL_SPOT;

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

    public String id() {
        return id;
    }

    public String nameKey() {
        return nameKey;
    }

    public String detailKey() {
        return detailKey;
    }

    public boolean dark() {
        return dark;
    }

    public double contrast() {
        return contrast;
    }

    public String displayName() {
        return I18n.tr(nameKey);
    }

    public String detail() {
        return I18n.tr(detailKey);
    }

    public M3Theme resolve() {
        return resolveWith(ThemeManager.palette().seed());
    }

    public M3Theme resolveWith(Color seed) {
        return M3Theme.fromSeed(seed == null ? ThemePalette.DEFAULT.seed() : seed,
                VARIANT, dark, contrast);
    }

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
