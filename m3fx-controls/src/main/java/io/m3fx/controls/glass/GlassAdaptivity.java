package io.m3fx.controls.glass;

import io.m3fx.core.theme.ColorRole;
import io.m3fx.core.theme.M3Theme;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;

public final class GlassAdaptivity {

    static final double MIDPOINT = 0.5;

    static final double CLEAR_BAND = 0.25;

    static final double SCRIM_REACH = 0.35;

    static final double MAX_SCRIM = 0.55;

    private static final Color DARK_THEME_TEXT = M3Theme.baseline(true).get(ColorRole.ON_SURFACE);
    private static final Color LIGHT_THEME_TEXT = M3Theme.baseline(false).get(ColorRole.ON_SURFACE);

    private GlassAdaptivity() {}

    public static GlassVariant suggestVariant(double backdropLuminance) {
        return Math.abs(clamp01(backdropLuminance) - MIDPOINT) < CLEAR_BAND
                ? GlassVariant.REGULAR
                : GlassVariant.CLEAR;
    }

    public static double scrimStrength(double backdropLuminance) {
        double distance = Math.abs(clamp01(backdropLuminance) - MIDPOINT);
        if (distance >= SCRIM_REACH) {
            return 0.0;
        }
        return MAX_SCRIM * (1.0 - distance / SCRIM_REACH);
    }

    public static Color readableTextOnGlass(boolean darkSceneTheme) {
        return darkSceneTheme ? DARK_THEME_TEXT : LIGHT_THEME_TEXT;
    }

    public static double averageLuminance(WritableImage image) {
        if (image == null || image.getWidth() < 1 || image.getHeight() < 1) {
            return MIDPOINT;
        }
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        int stride = Math.max(1, Math.max(w, h) / 256);
        double sum = 0;
        long count = 0;
        for (int y = 0; y < h; y += stride) {
            for (int x = 0; x < w; x += stride) {
                Color c = image.getPixelReader().getColor(x, y);
                if (c.getOpacity() < 0.05) {
                    continue;
                }
                double r = srgbToLinear(c.getRed());
                double g = srgbToLinear(c.getGreen());
                double b = srgbToLinear(c.getBlue());
                sum += 0.2126 * r + 0.7152 * g + 0.0722 * b;
                count++;
            }
        }
        return count == 0 ? MIDPOINT : clamp01(sum / count);
    }

    private static double srgbToLinear(double channel) {
        return channel <= 0.04045 ? channel / 12.92 : Math.pow((channel + 0.055) / 1.055, 2.4);
    }

    private static double clamp01(double value) {
        if (!Double.isFinite(value)) {
            return MIDPOINT;
        }
        return Math.max(0.0, Math.min(1.0, value));
    }
}
