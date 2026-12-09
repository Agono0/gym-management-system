package io.m3fx.core.token;

import javafx.scene.effect.DropShadow;
import javafx.scene.paint.Color;

public enum ElevationLevel {
    LEVEL0(0, 0, 0, 0),
    LEVEL1(1, 1, 3, 0.15),
    LEVEL2(2, 2, 6, 0.15),
    LEVEL3(3, 4, 8, 0.16),
    LEVEL4(4, 6, 12, 0.18),
    LEVEL5(5, 8, 16, 0.20);

    private final int level;
    private final double offsetY;
    private final double radius;
    private final double opacity;

    ElevationLevel(int level, double offsetY, double radius, double opacity) {
        this.level = level;
        this.offsetY = offsetY;
        this.radius = radius;
        this.opacity = opacity;
    }

    public int level() {
        return level;
    }

    public DropShadow toEffect(Color shadowColor) {
        Color c = shadowColor == null ? Color.BLACK : shadowColor;
        DropShadow shadow = new DropShadow();
        shadow.setOffsetX(0);
        shadow.setOffsetY(offsetY);
        shadow.setRadius(radius);
        shadow.setSpread(0);
        shadow.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), opacity));
        return shadow;
    }

    private static final ElevationLevel[] LEVELS = values();

    public static ElevationLevel of(int level) {
        return LEVELS[Math.min(5, Math.max(0, level))];
    }
}
